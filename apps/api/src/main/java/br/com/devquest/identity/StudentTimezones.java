package br.com.devquest.identity;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** O fuso que diz quando o dia do aluno vira. */
@Service
public class StudentTimezones {

    private static final ZoneId DEFAULT = ZoneId.of("America/Sao_Paulo");

    private final ProfileRepository profiles;

    StudentTimezones(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    /** Quem ainda não tem perfil segue o fuso de São Paulo, o mesmo que a coluna traz por padrão. */
    public ZoneId of(UUID user) {
        return profiles.find(user).map(profile -> ZoneId.of(profile.timezone())).orElse(DEFAULT);
    }

    /** O dia do aluno naquele momento. */
    public LocalDate day(UUID user, Instant at) {
        return at.atZone(of(user)).toLocalDate();
    }
}
