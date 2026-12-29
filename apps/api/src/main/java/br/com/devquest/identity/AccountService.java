package br.com.devquest.identity;

import br.com.devquest.identity.AttemptLimiter.Limit;
import br.com.devquest.shared.error.ApiException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/** Cadastro e confirmação de e-mail. */
@Service
class AccountService {

    private final UserRepository users;
    private final VerificationTokens tokens;
    private final Passwords passwords;
    private final AttemptLimiter limiter;
    private final AccountMailer mailer;
    private final ApplicationEventPublisher events;
    private final TransactionOperations transaction;
    private final IdentityProperties properties;

    AccountService(UserRepository users, VerificationTokens tokens, Passwords passwords, AttemptLimiter limiter,
            AccountMailer mailer, ApplicationEventPublisher events, TransactionOperations transaction,
            IdentityProperties properties) {
        this.users = users;
        this.tokens = tokens;
        this.passwords = passwords;
        this.limiter = limiter;
        this.mailer = mailer;
        this.events = events;
        this.transaction = transaction;
        this.properties = properties;
    }

    /** Quem chama não fica sabendo se o e-mail já tinha conta; só o dono do e-mail é avisado. */
    void register(String name, String email, String password, List<Consent> consents, String ip) {
        if (!new HashSet<>(consents).equals(new HashSet<>(properties.consents().current()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CONSENT_OUTDATED",
                    "Os termos mudaram. Recarregue a página e aceite a versão atual.");
        }
        limitEmails(email, ip);
        // Fora da transação, para não prender uma conexão do banco, e também para e-mail repetido.
        String hash = passwords.hash(password);
        transaction.executeWithoutResult(status -> {
            Optional<UUID> created = users.insertPending(name, email, hash);
            if (created.isPresent()) {
                UUID id = created.get();
                users.addRole(id, Role.STUDENT);
                users.addConsents(id, consents);
                events.publishEvent(mailer.confirmation(id, email, tokens.issue(id)));
            } else {
                users.findByEmail(email).ifPresent(this::warnOwner);
            }
        });
    }

    @Transactional
    public void verifyEmail(String token) {
        UUID userId = tokens.consume(token).filter(users::activate).orElseThrow(() -> new ApiException(
                HttpStatus.GONE, "TOKEN_INVALID", "Este link venceu ou já foi usado."));
        tokens.revokeAll(userId);
    }

    void resendVerification(String email, String ip) {
        limitEmails(email, ip);
        transaction.executeWithoutResult(status -> users.findByEmail(email)
                .filter(user -> user.status() == AccountStatus.PENDING_VERIFICATION)
                .ifPresent(user -> events.publishEvent(
                        mailer.confirmation(user.id(), email, tokens.issue(user.id())))));
    }

    private void warnOwner(User owner) {
        events.publishEvent(owner.status() == AccountStatus.PENDING_VERIFICATION
                ? mailer.repeatedWhilePending(owner.id(), owner.email(), tokens.issue(owner.id()))
                : mailer.alreadyRegistered(owner.id(), owner.email()));
    }

    /** Impede encher a caixa de alguém. O limite por IP é folgado, porque uma turma inteira usa a mesma rede. */
    private void limitEmails(String email, String ip) {
        limiter.register(List.of(Limit.of("mail-email", email, 5), Limit.of("mail-ip", ip, 100)));
    }
}
