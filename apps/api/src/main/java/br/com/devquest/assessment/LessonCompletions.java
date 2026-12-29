package br.com.devquest.assessment;

import br.com.devquest.assessment.LessonSessions.Attempt;
import br.com.devquest.assessment.LessonSessions.Session;
import br.com.devquest.content.Catalog.LessonNode;
import br.com.devquest.content.Catalog.PageInfo;
import br.com.devquest.content.StudyLessons;
import br.com.devquest.content.StudyLessons.StudyLesson;
import br.com.devquest.content.StudyLessons.Titles;
import br.com.devquest.gamification.Achievements.Achievement;
import br.com.devquest.gamification.Missions.Mission;
import br.com.devquest.gamification.Rewards;
import br.com.devquest.gamification.Rewards.LessonCompletion;
import br.com.devquest.gamification.Rewards.Milestones;
import br.com.devquest.gamification.Rewards.Stats;
import br.com.devquest.gamification.Rewards.XpEntry;
import br.com.devquest.progress.LessonRecords;
import br.com.devquest.progress.LessonRecords.Outcome;
import br.com.devquest.shared.error.ApiException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Concluir uma lição, com nota e XP calculados aqui, e a lista do que já foi concluído. */
@Service
class LessonCompletions {

    private final JdbcClient jdbc;
    private final LessonSessions sessions;
    private final StudyLessons lessons;
    private final LessonRecords records;
    private final Rewards rewards;

    LessonCompletions(JdbcClient jdbc, LessonSessions sessions, StudyLessons lessons, LessonRecords records,
            Rewards rewards) {
        this.jdbc = jdbc;
        this.sessions = sessions;
        this.lessons = lessons;
        this.records = records;
        this.rewards = rewards;
    }

    /** @param xpEarned só o que a lição rendeu; o das missões vem em completedMissions */
    record CompletionResult(int score, boolean firstCompletion, int xpEarned, List<XpEntry> xpBreakdown, Stats stats,
            boolean leveledUp, List<Achievement> unlockedAchievements, List<Mission> completedMissions,
            boolean pathCompleted, LessonNode nextLesson) {
    }

    record HistoryItem(UUID lessonId, String title, String pathTitle, int score, Instant completedAt, int xpEarned) {
    }

    record HistoryPage(List<HistoryItem> items, PageInfo page) {
    }

    private record Completed(UUID id, UUID lessonId, UUID lessonVersionId, int score, Instant completedAt) {
    }

    /** Tudo ou nada: passagem, progresso, trilha, XP, sequência, missões e conquistas. Repetir só lê o gravado. */
    @Transactional
    public CompletionResult complete(UUID user, UUID id) {
        Session session = sessions.find(user, id, " FOR UPDATE");
        StudyLesson lesson = lessons.version(session.versionId());
        if (session.completedAt() != null) {
            return result(user, lesson, id, session.score(), session.completedAt());
        }
        List<Attempt> attempts = sessions.attempts(id);
        int total = lesson.questions().size();
        if (attempts.stream().filter(Attempt::correct).count() < total) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "QUESTIONS_PENDING",
                    "Acerte todas as questões antes de concluir a lição.");
        }
        int score = score(attempts, total);
        Instant at = jdbc.sql("""
                        UPDATE lesson_sessions SET completed_at = now(), score = :score
                        WHERE id = :id RETURNING completed_at""")
                .param("score", score)
                .param("id", id)
                .query(OffsetDateTime.class).single().toInstant();
        records.completed(user, lesson.pathId(), lesson.lessonId(), score, at);
        // Só ler não mostra acerto: sem questões, a lição paga o XP dela, mas não o bônus.
        boolean perfect = total > 0 && score == 100;
        boolean first = records.outcome(user, lesson.pathId(), lesson.lessonId(), at).first();
        rewards.lessonCompleted(
                new LessonCompletion(user, lesson.lessonId(), id, lesson.xpReward(), first, perfect, at));
        return result(user, lesson, id, score, at);
    }

    /** Uma linha por conclusão, da mais nova para a mais antiga; refazer também conta. */
    @Transactional(readOnly = true)
    public HistoryPage history(UUID user, int page, int size) {
        long total = jdbc.sql("SELECT count(*) FROM lesson_sessions WHERE user_id = :user AND completed_at IS NOT NULL")
                .param("user", user)
                .query(Long.class).single();
        List<Completed> completed = jdbc.sql("""
                        SELECT id, lesson_id, lesson_version_id, score, completed_at FROM lesson_sessions
                        WHERE user_id = :user AND completed_at IS NOT NULL
                        ORDER BY completed_at DESC, id LIMIT :size OFFSET :offset""")
                .param("user", user)
                .param("size", size)
                .param("offset", (long) page * size)
                .query((row, number) -> new Completed(row.getObject("id", UUID.class),
                        row.getObject("lesson_id", UUID.class), row.getObject("lesson_version_id", UUID.class),
                        row.getInt("score"), row.getObject("completed_at", OffsetDateTime.class).toInstant()))
                .list();
        Map<UUID, Titles> titles = lessons.titles(completed.stream().map(Completed::lessonVersionId).toList());
        Map<UUID, Integer> xp = rewards.earnedIn(user, completed.stream().map(Completed::id).toList());
        List<HistoryItem> items = completed.stream().map(session -> {
            Titles names = titles.get(session.lessonVersionId());
            return new HistoryItem(session.lessonId(), names.lesson(), names.path(), session.score(),
                    session.completedAt(), xp.getOrDefault(session.id(), 0));
        }).toList();
        return new HistoryPage(items, new PageInfo(page, size, total, (total + size - 1) / size));
    }

    /** Percentual de acerto na primeira tentativa, arredondado para baixo: 100 só com tudo certo. */
    static int score(List<Attempt> attempts, int questions) {
        long firstTry = attempts.stream().filter(attempt -> attempt.number() == 1 && attempt.correct()).count();
        return questions == 0 ? 100 : (int) (firstTry * 100 / questions);
    }

    private CompletionResult result(UUID user, StudyLesson lesson, UUID id, int score, Instant at) {
        Outcome outcome = records.outcome(user, lesson.pathId(), lesson.lessonId(), at);
        List<XpEntry> xp = rewards.earnedIn(id);
        Milestones milestones = rewards.milestones(user, at);
        return new CompletionResult(score, outcome.first(), xp.stream().mapToInt(XpEntry::amount).sum(), xp,
                rewards.stats(user, Instant.now()), milestones.leveledUp(), milestones.achievements(),
                milestones.missions(), outcome.pathCompleted(), outcome.next());
    }
}
