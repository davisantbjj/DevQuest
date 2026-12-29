package br.com.devquest.gamification;

import br.com.devquest.gamification.Rewards.Stats;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class GamificationController {

    private final Rewards rewards;

    GamificationController(Rewards rewards) {
        this.rewards = rewards;
    }

    @GetMapping("/me/gamification")
    Stats stats(Authentication user) {
        return rewards.stats(UUID.fromString(user.getName()));
    }
}
