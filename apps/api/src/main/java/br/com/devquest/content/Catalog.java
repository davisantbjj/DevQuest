package br.com.devquest.content;

import br.com.devquest.content.PathTree.AdminPath;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * O que qualquer visitante vê. Quem junta a isto o progresso do aluno é o módulo progress. Uma trilha só aparece se ela e a área dela estiverem publicadas, e uma jornada,
 * se tiver ao menos uma trilha visível.
 */
@Repository
public class Catalog {

    private static final String VISIBLE = """
            FROM learning_paths p JOIN learning_areas a ON a.id = p.area_id AND a.status = 'PUBLISHED'
            """;
    /** Tira os acentos, como faz CatalogText.searchPattern com o que a pessoa digitou. */
    private static final String SEARCH = """
             AND translate(lower(p.title || ' ' || p.description), 'áàâãäéèêëíìîïóòôõöúùûüçñ',
               'aaaaaeeeeiiiiooooouuuucn') LIKE :q
            """;
    /** Só conta a lição que está no ar. */
    private static final String SIZE = """
             LEFT JOIN LATERAL (
               SELECT count(*) AS lesson_count, coalesce(sum(v.estimated_minutes), 0) AS estimated_minutes
               FROM lesson_versions v JOIN lessons l ON l.id = v.lesson_id JOIN units u ON u.id = l.unit_id
                 JOIN modules m ON m.id = u.module_id
               WHERE m.path_id = p.id AND v.status = 'PUBLISHED') AS size ON true
            """;
    /** Completa "FROM lessons l": só passa a lição com versão no ar, em trilha e área publicadas. */
    static final String LESSON_ON_AIR = """
            JOIN lesson_versions v ON v.lesson_id = l.id AND v.status = 'PUBLISHED'
              JOIN units u ON u.id = l.unit_id
              JOIN modules m ON m.id = u.module_id
              JOIN learning_paths p ON p.id = m.path_id AND p.status = 'PUBLISHED'
              JOIN learning_areas a ON a.id = p.area_id AND a.status = 'PUBLISHED'
            """;
    private static final String COLUMNS = "SELECT p.id, p.slug, p.title, p.description, p.area_id, p.difficulty, "
            + "size.lesson_count, size.estimated_minutes ";

    private final JdbcClient jdbc;
    private final PathTree tree;

    Catalog(JdbcClient jdbc, PathTree tree) {
        this.jdbc = jdbc;
        this.tree = tree;
    }

    public record Area(UUID id, String slug, String title, String description) {
    }

    /** @param enrollment null para o visitante e para quem não começou a trilha */
    public record PathSummary(UUID id, String slug, String title, String description, UUID areaId, Level difficulty,
            int estimatedMinutes, int lessonCount, EnrollmentState enrollment) {

        public PathSummary with(EnrollmentState state) {
            return new PathSummary(id, slug, title, description, areaId, difficulty, estimatedMinutes, lessonCount,
                    state);
        }
    }

    public enum EnrollmentStatus {
        ACTIVE,
        COMPLETED
    }

    /** @param progressPercent conta as lições concluídas e as dispensadas */
    public record EnrollmentState(EnrollmentStatus status, int completedLessons, int skippedLessons,
            int progressPercent) {
    }

    public record PageInfo(int page, int size, long totalItems, long totalPages) {
    }

    public record PathPage(List<PathSummary> items, PageInfo page) {
    }

    public record Prerequisite(UUID id, String title, boolean met) {
    }

    public record UnitNode(UUID id, String title, List<LessonNode> lessons) {
    }

    /**
     * @param missingPrerequisites o que falta concluir além da lição anterior; pode ser de outra trilha
     */
    public record LessonNode(UUID id, String title, int estimatedMinutes, LessonState state, Integer bestScore,
            List<Prerequisite> missingPrerequisites) {
    }

    public enum LessonState {
        LOCKED,
        AVAILABLE,
        IN_PROGRESS,
        /** Dispensada pelo nivelamento ou pelo teste do módulo. */
        SKIPPED,
        COMPLETED;

        /** Não segura a lição seguinte nem a trilha. */
        public boolean done() {
            return this == COMPLETED || this == SKIPPED;
        }
    }

    /** Uma lição no ar, no lugar dela, com os pré-requisitos extras que o aluno também consegue abrir. */
    public record PathLesson(UUID pathId, UUID unitId, UUID id, String title, int estimatedMinutes,
            List<Needed> prerequisites) {
    }

    public record Needed(UUID id, String title) {
    }

    public record ModuleNode(UUID id, String title, List<UnitNode> units) {
    }

    public record PathDetail(PathSummary path, List<Prerequisite> prerequisites, List<ModuleNode> modules) {

        /** O mesmo mapa, visto por um aluno. */
        public PathDetail with(PathSummary summary, List<Prerequisite> needed, List<LessonNode> lessons) {
            Map<UUID, LessonNode> byId = lessons.stream()
                    .collect(Collectors.toMap(LessonNode::id, Function.identity()));
            return new PathDetail(summary, needed, modules.stream()
                    .map(module -> new ModuleNode(module.id(), module.title(), module.units().stream()
                            .map(unit -> new UnitNode(unit.id(), unit.title(), unit.lessons().stream()
                                    .map(lesson -> byId.getOrDefault(lesson.id(), lesson)).toList()))
                            .toList()))
                    .toList());
        }
    }

    public record JourneySummary(UUID id, String slug, String title, String description, int pathCount,
            int estimatedMinutes) {
    }

    public record JourneyDetail(JourneySummary journey, List<PathSummary> paths) {
    }

    private record PathRow(UUID id, String slug, String title, String description, UUID areaId, Level difficulty,
            int lessonCount, int estimatedMinutes) {

        PathSummary summary() {
            return new PathSummary(id, slug, title, description, areaId, difficulty, estimatedMinutes, lessonCount,
                    null);
        }
    }

    private record LessonRow(UUID pathId, UUID unitId, UUID id, String title, int estimatedMinutes) {
    }

    private record NeededRow(UUID lessonId, UUID id, String title) {
    }

    private record JourneyRow(UUID id, String slug, String title, String description, int pathCount,
            int estimatedMinutes) {

        JourneySummary summary() {
            return new JourneySummary(id, slug, title, description, pathCount, estimatedMinutes);
        }
    }

    List<Area> areas() {
        return jdbc.sql("""
                        SELECT id, slug, title, description FROM learning_areas
                        WHERE status = 'PUBLISHED' ORDER BY title, id""")
                .query(Area.class).list();
    }

    /** Da mais fácil para a mais difícil; no mesmo nível, na ordem em que foram criadas. */
    public PathPage paths(UUID areaId, Level difficulty, String q, int page, int size) {
        String where = "WHERE p.status = 'PUBLISHED'"
                + (areaId == null ? "" : " AND p.area_id = :area")
                + (difficulty == null ? "" : " AND p.difficulty = :difficulty")
                + (q == null || q.isBlank() ? "" : SEARCH);
        long total = filter(jdbc.sql("SELECT count(*) " + VISIBLE + where), areaId, difficulty, q)
                .query(Long.class).single();
        List<PathSummary> items = filter(jdbc.sql(COLUMNS + VISIBLE + SIZE + where + """
                         ORDER BY array_position(ARRAY['BEGINNER', 'BASIC', 'INTERMEDIATE', 'ADVANCED'], p.difficulty),
                           p.created_at, p.id
                        LIMIT :size OFFSET :offset"""), areaId, difficulty, q)
                .param("size", size)
                .param("offset", (long) page * size)
                .query(PathRow.class).list().stream().map(PathRow::summary).toList();
        return new PathPage(items, new PageInfo(page, size, total, (total + size - 1) / size));
    }

    public Optional<PathDetail> path(String slug) {
        return jdbc.sql(COLUMNS + VISIBLE + SIZE + "WHERE p.status = 'PUBLISHED' AND p.slug = :slug").param("slug", slug)
                .query(PathRow.class).optional().map(this::detail);
    }

    public List<JourneySummary> journeys() {
        return journeyRows("").query(JourneyRow.class).list().stream().map(JourneyRow::summary).toList();
    }

    /** A que tem mais das trilhas pedidas; no empate, a mais completa. Sem nenhuma delas, não serve. */
    public Optional<JourneySummary> journeyWith(Collection<UUID> paths) {
        Map<UUID, Integer> shared = new HashMap<>();
        if (!paths.isEmpty()) {
            jdbc.sql("SELECT journey_id FROM journey_paths WHERE path_id IN (:paths)").param("paths", paths)
                    .query(UUID.class).list().forEach(journey -> shared.merge(journey, 1, Integer::sum));
        }
        return journeys().stream()
                .filter(journey -> paths.isEmpty() || shared.containsKey(journey.id()))
                .min(Comparator.comparing((JourneySummary journey) -> -shared.getOrDefault(journey.id(), 0))
                        .thenComparing(journey -> -journey.pathCount()));
    }

    public Optional<JourneyDetail> journey(String slug) {
        return journeyRows("AND j.slug = :slug").param("slug", slug).query(JourneyRow.class).optional()
                .map(this::detail);
    }

    public Optional<JourneyDetail> journey(UUID id) {
        return journeyRows("AND j.id = :id").param("id", id).query(JourneyRow.class).optional().map(this::detail);
    }

    /** As trilhas visíveis entre as pedidas, sem ordem definida. */
    public List<PathSummary> paths(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql(COLUMNS + VISIBLE + SIZE + "WHERE p.status = 'PUBLISHED' AND p.id IN (:ids)")
                .param("ids", ids)
                .query(PathRow.class).list().stream().map(PathRow::summary).toList();
    }

    /** As lições no ar das trilhas visíveis pedidas, na ordem de estudo de cada trilha. */
    public List<PathLesson> lessons(Collection<UUID> pathIds) {
        if (pathIds.isEmpty()) {
            return List.of();
        }
        // O que está fora do ar não pode ser estudado; exigi-lo trancaria a lição.
        Map<UUID, List<Needed>> needed = jdbc.sql("""
                        SELECT r.lesson_id, l.id, v.title
                        FROM lesson_prerequisites r
                          JOIN lessons target ON target.id = r.lesson_id
                          JOIN units tu ON tu.id = target.unit_id
                          JOIN modules tm ON tm.id = tu.module_id AND tm.path_id IN (:ids)
                          JOIN lessons l ON l.id = r.prerequisite_lesson_id
                          %s
                        ORDER BY v.title, l.id""".formatted(LESSON_ON_AIR))
                .param("ids", pathIds)
                .query(NeededRow.class).list().stream()
                .collect(Collectors.groupingBy(NeededRow::lessonId,
                        Collectors.mapping(row -> new Needed(row.id(), row.title()), Collectors.toList())));
        return jdbc.sql("""
                        SELECT m.path_id, l.unit_id, l.id, v.title, v.estimated_minutes
                        FROM lessons l
                          %s
                        WHERE m.path_id IN (:ids)
                        ORDER BY m.path_id, m.position, u.position, l.position""".formatted(LESSON_ON_AIR))
                .param("ids", pathIds)
                .query(LessonRow.class).list().stream()
                .map(row -> new PathLesson(row.pathId(), row.unitId(), row.id(), row.title(), row.estimatedMinutes(),
                        needed.getOrDefault(row.id(), List.of())))
                .toList();
    }

    private JourneyDetail detail(JourneyRow journey) {
        return new JourneyDetail(journey.summary(), jdbc.sql(COLUMNS + VISIBLE + SIZE + """
                          JOIN journey_paths jp ON jp.path_id = p.id AND jp.journey_id = :id
                        WHERE p.status = 'PUBLISHED' ORDER BY jp.position""")
                .param("id", journey.id())
                .query(PathRow.class).list().stream().map(PathRow::summary).toList());
    }

    private JdbcClient.StatementSpec journeyRows(String filter) {
        return jdbc.sql("""
                SELECT j.id, j.slug, j.title, j.description, count(*) AS path_count,
                  sum(size.estimated_minutes) AS estimated_minutes
                FROM journeys j
                  JOIN journey_paths jp ON jp.journey_id = j.id
                  JOIN learning_paths p ON p.id = jp.path_id AND p.status = 'PUBLISHED'
                  JOIN learning_areas a ON a.id = p.area_id AND a.status = 'PUBLISHED'
                  %s
                WHERE j.status = 'PUBLISHED' %s
                GROUP BY j.id ORDER BY j.title, j.id""".formatted(SIZE, filter));
    }

    private PathDetail detail(PathRow path) {
        AdminPath full = tree.get(path.id());
        List<Prerequisite> prerequisites = jdbc.sql("SELECT p.id, p.title, false AS met " + VISIBLE + """
                          JOIN path_prerequisites r ON r.prerequisite_path_id = p.id AND r.path_id = :id
                        WHERE p.status = 'PUBLISHED' ORDER BY p.title, p.id""")
                .param("id", path.id())
                .query(Prerequisite.class).list();
        List<PathLesson> onAir = lessons(List.of(path.id()));
        // O visitante só vê aberta a primeira lição.
        Map<UUID, List<LessonNode>> lessons = onAir.stream()
                .collect(Collectors.groupingBy(PathLesson::unitId, Collectors.mapping(
                        lesson -> new LessonNode(lesson.id(), lesson.title(), lesson.estimatedMinutes(),
                                lesson == onAir.getFirst() ? LessonState.AVAILABLE : LessonState.LOCKED, null,
                                List.of()),
                        Collectors.toList())));
        List<ModuleNode> modules = full.modules().stream()
                .map(module -> new ModuleNode(module.id(), module.title(), module.units().stream()
                        .map(unit -> new UnitNode(unit.id(), unit.title(),
                                lessons.getOrDefault(unit.id(), List.of()))).toList()))
                .toList();
        return new PathDetail(path.summary(), prerequisites, modules);
    }

    private static JdbcClient.StatementSpec filter(JdbcClient.StatementSpec sql, UUID areaId, Level difficulty,
            String q) {
        JdbcClient.StatementSpec filtered = sql;
        if (areaId != null) {
            filtered = filtered.param("area", areaId);
        }
        if (difficulty != null) {
            filtered = filtered.param("difficulty", difficulty.name());
        }
        if (q != null && !q.isBlank()) {
            filtered = filtered.param("q", CatalogText.searchPattern(q));
        }
        return filtered;
    }
}
