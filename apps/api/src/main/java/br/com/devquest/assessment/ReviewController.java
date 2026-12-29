package br.com.devquest.assessment;

import br.com.devquest.assessment.Reviews.ReviewAttemptRequest;
import br.com.devquest.assessment.Reviews.ReviewQueue;
import br.com.devquest.assessment.Reviews.ReviewResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** A revisão do dia. */
@RestController
@RequestMapping("/api/v1/me/reviews")
class ReviewController {

    private final Reviews reviews;

    ReviewController(Reviews reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    ReviewQueue queue(@RequestParam(defaultValue = "10") @Min(1) @Max(20) int limit, Authentication user) {
        return reviews.queue(UUID.fromString(user.getName()), limit);
    }

    @PostMapping("/attempts")
    ReviewResult answer(@Valid @RequestBody ReviewAttemptRequest body, Authentication user) {
        return reviews.answer(UUID.fromString(user.getName()), body);
    }
}
