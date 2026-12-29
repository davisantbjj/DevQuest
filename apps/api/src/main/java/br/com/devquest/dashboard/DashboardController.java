package br.com.devquest.dashboard;

import br.com.devquest.gamification.Missions.Mission;
import br.com.devquest.gamification.Rewards;
import br.com.devquest.gamification.Rewards.Stats;
import br.com.devquest.gamification.StudyTotals;
import br.com.devquest.identity.StudentTimezones;
import br.com.devquest.progress.StudentJourneys;
import br.com.devquest.progress.StudentJourneys.MyJourney;
import br.com.devquest.progress.StudentPaths;
import br.com.devquest.progress.StudentPaths.Enrollment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tudo o que a tela inicial mostra, em um pedido só. */
@RestController
class DashboardController {

    private final Rewards rewards;
    private final StudyTotals totals;
    private final StudentTimezones timezones;
    private final StudentJourneys journeys;
    private final StudentPaths paths;

    DashboardController(Rewards rewards, StudyTotals totals, StudentTimezones timezones, StudentJourneys journeys,
            StudentPaths paths) {
        this.rewards = rewards;
        this.totals = totals;
        this.timezones = timezones;
        this.journeys = journeys;
        this.paths = paths;
    }

    /** @param journey null para quem não segue nenhuma */
    record Dashboard(Stats stats, MyJourney journey, List<Enrollment> enrollments, List<Mission> missions,
            int reviewsDue) {
    }

    @GetMapping("/api/v1/me/dashboard")
    Dashboard dashboard(Authentication authentication) {
        UUID user = UUID.fromString(authentication.getName());
        Instant now = Instant.now();
        // Antes do total: consultar as missões entrega a que já foi cumprida.
        List<Mission> missions = rewards.missions(user, now);
        return new Dashboard(rewards.stats(user, now), journeys.of(user).orElse(null), paths.enrollments(user),
                missions, totals.reviewsDue(user, timezones.day(user, now)));
    }
}
