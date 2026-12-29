package br.com.devquest.identity;

import br.com.devquest.identity.Profile.ExperienceLevel;
import br.com.devquest.identity.Profile.StartingPoint;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ProfileRepository {

    private final JdbcClient jdbc;

    ProfileRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Vazio enquanto a pessoa não termina a primeira configuração. */
    Optional<Profile> find(UUID userId) {
        return jdbc.sql("SELECT * FROM student_profiles WHERE user_id = :id").param("id", userId)
                .query((row, index) -> new Profile(
                        row.getString("university_course"),
                        StartingPoint.valueOf(row.getString("starting_point")),
                        ExperienceLevel.valueOf(row.getString("experience_level")),
                        list(row, "goals"),
                        list(row, "prior_knowledge"),
                        row.getString("timezone"),
                        row.getInt("daily_goal_minutes")))
                .optional();
    }

    void save(UUID userId, Profile profile) {
        jdbc.sql("""
                        INSERT INTO student_profiles (user_id, university_course, starting_point, experience_level,
                          goals, prior_knowledge, timezone, daily_goal_minutes, onboarding_completed_at)
                        VALUES (:id, :course, :start, :level, :goals, :knowledge, :timezone, :minutes, now())
                        ON CONFLICT (user_id) DO UPDATE SET
                          university_course = excluded.university_course,
                          starting_point = excluded.starting_point,
                          experience_level = excluded.experience_level,
                          goals = excluded.goals,
                          prior_knowledge = excluded.prior_knowledge,
                          timezone = excluded.timezone,
                          daily_goal_minutes = excluded.daily_goal_minutes""")
                .param("id", userId)
                .param("course", profile.universityCourse())
                .param("start", profile.startingPoint().name())
                .param("level", profile.experienceLevel().name())
                .param("goals", profile.goals().toArray(String[]::new))
                .param("knowledge", profile.priorKnowledge().toArray(String[]::new))
                .param("timezone", profile.timezone())
                .param("minutes", profile.dailyGoalMinutes())
                .update();
    }

    private static List<String> list(ResultSet row, String column) throws SQLException {
        return List.of((String[]) row.getArray(column).getArray());
    }
}
