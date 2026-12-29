package br.com.devquest.assessment;

import br.com.devquest.assessment.LessonCompletions.CompletionResult;
import br.com.devquest.assessment.LessonCompletions.HistoryPage;
import br.com.devquest.assessment.LessonSessions.AttemptRequest;
import br.com.devquest.assessment.LessonSessions.AttemptResult;
import br.com.devquest.assessment.LessonSessions.LessonSession;
import br.com.devquest.assessment.LessonSessions.Opened;
import br.com.devquest.assessment.StudyRecord.SkillProgress;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Abrir, retomar, responder e concluir uma lição. */
@RestController
@RequestMapping("/api/v1")
class StudyController {

    private final LessonSessions sessions;
    private final LessonCompletions completions;
    private final StudyRecord record;

    StudyController(LessonSessions sessions, LessonCompletions completions, StudyRecord record) {
        this.sessions = sessions;
        this.completions = completions;
        this.record = record;
    }

    @PostMapping("/lessons/{lessonId}/sessions")
    ResponseEntity<LessonSession> start(@PathVariable UUID lessonId, Authentication user) {
        Opened opened = sessions.start(id(user), lessonId);
        return ResponseEntity.status(opened.created() ? HttpStatus.CREATED : HttpStatus.OK).body(opened.session());
    }

    @GetMapping("/lesson-sessions/{sessionId}")
    LessonSession get(@PathVariable UUID sessionId, Authentication user) {
        return sessions.get(id(user), sessionId);
    }

    @PostMapping("/lesson-sessions/{sessionId}/attempts")
    AttemptResult answer(@PathVariable UUID sessionId, @Valid @RequestBody AttemptRequest body, Authentication user) {
        return sessions.answer(id(user), sessionId, body);
    }

    @PostMapping("/lesson-sessions/{sessionId}/completion")
    CompletionResult complete(@PathVariable UUID sessionId, Authentication user) {
        return completions.complete(id(user), sessionId);
    }

    @GetMapping("/me/history")
    HistoryPage history(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, Authentication user) {
        return completions.history(id(user), page, size);
    }

    @GetMapping("/me/skills")
    List<SkillProgress> skills(Authentication user) {
        return record.skills(id(user));
    }

    private static UUID id(Authentication user) {
        return UUID.fromString(user.getName());
    }
}
