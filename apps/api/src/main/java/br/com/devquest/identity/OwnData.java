package br.com.devquest.identity;

import br.com.devquest.identity.AttemptLimiter.Limit;
import br.com.devquest.shared.error.ApiException;
import br.com.devquest.shared.error.FieldProblem;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/** O que a LGPD garante à pessoa: levar os próprios dados e excluir a conta. */
@Service
class OwnData {

    private final List<PersonalData> parts;
    private final UserRepository users;
    private final Passwords passwords;
    private final AttemptLimiter limiter;
    private final AccountMailer mailer;
    private final ApplicationEventPublisher events;
    private final TransactionOperations transaction;

    OwnData(List<PersonalData> parts, UserRepository users, Passwords passwords, AttemptLimiter limiter,
            AccountMailer mailer, ApplicationEventPublisher events, TransactionOperations transaction) {
        this.parts = parts;
        this.users = users;
        this.passwords = passwords;
        this.limiter = limiter;
        this.mailer = mailer;
        this.events = events;
        this.transaction = transaction;
    }

    /** Todas as partes vêm do mesmo instante, mesmo que a pessoa esteja estudando em outro aparelho. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> export(UUID user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("geradoEm", Instant.now());
        parts.forEach(part -> data.putAll(part.export(user)));
        return data;
    }

    /** Não tem volta. Quem chama encerra as sessões depois. */
    void delete(User user, String password) {
        checkPassword(user, password);
        transaction.executeWithoutResult(status -> {
            users.lockAdmins();
            User current = users.lockById(user.id())
                    .filter(found -> found.status() == AccountStatus.ACTIVE).orElseThrow(ApiException::notFound);
            users.requireAnotherAdmin(current.id());
            events.publishEvent(mailer.accountDeleted(current.id(), current.email()));
            erase(current.id());
        });
    }

    /**
     * Refaz uma exclusão que a restauração de uma cópia de segurança desfez. A pessoa já confirmou e já foi avisada na
     * primeira vez. Devolve falso se não há o que apagar.
     */
    boolean eraseAgain(UUID id) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            users.lockAdmins();
            boolean present = users.lockById(id).filter(user -> user.status() != AccountStatus.DELETED).isPresent();
            if (present) {
                erase(id);
            }
            return present;
        }));
    }

    private void erase(UUID id) {
        events.publishEvent(new AccountChanged(id, "USER_DELETED", id, Map.of()));
        parts.forEach(part -> part.erase(id));
    }

    /** Quem achar o aparelho aberto não apaga a conta sem a senha, nem a descobre por tentativas. */
    private void checkPassword(User user, String password) {
        if (user.passwordHash() == null) {
            return;
        }
        if (password == null || password.isEmpty()) {
            throw ApiException.invalidField("password", "Digite sua senha.");
        }
        List<Limit> limit = List.of(Limit.of("delete-account", user.id().toString(), 5));
        limiter.register(limit);
        if (!passwords.matches(password, user.passwordHash())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "WRONG_PASSWORD", "Senha incorreta.",
                    List.of(new FieldProblem("password", "Senha incorreta.")));
        }
        limiter.reset(limit.getFirst());
    }
}
