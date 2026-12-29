package br.com.devquest.assessment;

import br.com.devquest.assessment.LevelAssessments.AcceptanceResult;
import br.com.devquest.assessment.LevelAssessments.AssessmentAcceptance;
import br.com.devquest.assessment.LevelAssessments.AssessmentAnswer;
import br.com.devquest.assessment.LevelAssessments.AssessmentStart;
import br.com.devquest.assessment.LevelAssessments.AssessmentState;
import br.com.devquest.assessment.PlacementTests.PlacementResult;
import br.com.devquest.assessment.PlacementTests.PlacementSubmission;
import br.com.devquest.assessment.PlacementTests.PlacementTest;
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

/** O nivelamento da entrada e o teste para pular um módulo. */
@RestController
@RequestMapping("/api/v1")
class PlacementController {

    private final LevelAssessments assessments;
    private final PlacementTests tests;

    PlacementController(LevelAssessments assessments, PlacementTests tests) {
        this.assessments = assessments;
        this.tests = tests;
    }

    @PostMapping("/me/level-assessments")
    ResponseEntity<AssessmentState> start(@Valid @RequestBody AssessmentStart body, Authentication user) {
        LevelAssessments.Opened opened = assessments.start(id(user), body);
        return ResponseEntity.status(opened.created() ? HttpStatus.CREATED : HttpStatus.OK).body(opened.state());
    }

    @GetMapping("/me/level-assessments/latest")
    AssessmentState latest(Authentication user) {
        return assessments.latestState(id(user));
    }

    @GetMapping("/level-assessments/{assessmentId}")
    AssessmentState get(@PathVariable UUID assessmentId, Authentication user) {
        return assessments.get(id(user), assessmentId);
    }

    @PostMapping("/level-assessments/{assessmentId}/answers")
    AssessmentState answer(@PathVariable UUID assessmentId, @Valid @RequestBody AssessmentAnswer body,
            Authentication user) {
        return assessments.answer(id(user), assessmentId, body);
    }

    @PostMapping("/level-assessments/{assessmentId}/finish")
    AssessmentState finish(@PathVariable UUID assessmentId, Authentication user) {
        return assessments.finish(id(user), assessmentId);
    }

    @PostMapping("/level-assessments/{assessmentId}/acceptance")
    AcceptanceResult accept(@PathVariable UUID assessmentId, @Valid @RequestBody AssessmentAcceptance body,
            Authentication user) {
        return assessments.accept(id(user), assessmentId, body);
    }

    @PostMapping("/modules/{moduleId}/placement-tests")
    ResponseEntity<PlacementTest> startTest(@PathVariable UUID moduleId, Authentication user) {
        PlacementTests.Opened opened = tests.start(id(user), moduleId);
        return ResponseEntity.status(opened.created() ? HttpStatus.CREATED : HttpStatus.OK).body(opened.test());
    }

    @GetMapping("/placement-tests/{testId}")
    PlacementTest test(@PathVariable UUID testId, Authentication user) {
        return tests.get(id(user), testId);
    }

    @PostMapping("/placement-tests/{testId}/submission")
    PlacementResult submit(@PathVariable UUID testId, @Valid @RequestBody PlacementSubmission body,
            Authentication user) {
        return tests.submit(id(user), testId, body);
    }

    private static UUID id(Authentication user) {
        return UUID.fromString(user.getName());
    }
}
