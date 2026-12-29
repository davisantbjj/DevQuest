package br.com.devquest.gamification;

import br.com.devquest.gamification.Achievements.Achievement;
import br.com.devquest.gamification.Missions.Mission;
import br.com.devquest.gamification.Rewards.Stats;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class GamificationController {

    private final Rewards rewards;
    private final Achievements achievements;

    GamificationController(Rewards rewards, Achievements achievements) {
        this.rewards = rewards;
        this.achievements = achievements;
    }

    @GetMapping("/me/gamification")
    Stats stats(Authentication user) {
        return rewards.stats(UUID.fromString(user.getName()), Instant.now());
    }

    @GetMapping("/me/achievements")
    List<Achievement> achievements(Authentication user) {
        return achievements.list(UUID.fromString(user.getName()), Instant.now());
    }

    @GetMapping("/me/missions")
    List<Mission> missions(Authentication user) {
        return rewards.missions(UUID.fromString(user.getName()), Instant.now());
    }
}
