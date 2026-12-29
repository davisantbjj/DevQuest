package br.com.devquest.assessment;

import br.com.devquest.assessment.LessonSessions.AttemptRequest;
import br.com.devquest.assessment.LessonSessions.AttemptResult;
import br.com.devquest.assessment.LessonSessions.LessonSession;
import br.com.devquest.assessment.LessonSessions.Opened;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Abrir, retomar e responder uma lição. Concluir chega na parte 7. */
@RestController
@RequestMapping("/api/v1")
class StudyController {

    private final LessonSessions sessions;

    StudyController(LessonSessions sessions) {
        this.sessions = sessions;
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

    private static UUID id(Authentication user) {
        return UUID.fromString(user.getName());
    }
}
