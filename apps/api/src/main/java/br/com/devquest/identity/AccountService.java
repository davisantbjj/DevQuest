package br.com.devquest.identity;

import br.com.devquest.identity.AttemptLimiter.Limit;
import br.com.devquest.identity.VerificationTokens.Purpose;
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

/** Cadastro, confirmação de e-mail, recuperação de senha e aceite dos termos. */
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
        requireCurrent(consents);
        limitEmails(email, ip);
        // Fora da transação, para não prender uma conexão do banco, e também para e-mail repetido.
        String hash = passwords.hash(password);
        transaction.executeWithoutResult(status -> {
            Optional<UUID> created = users.insertPending(name, email, hash);
            if (created.isPresent()) {
                UUID id = created.get();
                users.addRole(id, Role.STUDENT);
                users.addConsents(id, consents);
                events.publishEvent(mailer.confirmation(id, email, tokens.issue(id, Purpose.EMAIL_VERIFICATION)));
            } else {
                users.findByEmail(email).ifPresent(this::warnOwner);
            }
        });
    }

    @Transactional
    public void verifyEmail(String token) {
        UUID userId = tokens.consume(token, Purpose.EMAIL_VERIFICATION).filter(users::activate).orElseThrow(AccountService::invalidToken);
        tokens.revokeAll(userId, Purpose.EMAIL_VERIFICATION);
    }

    void resendVerification(String email, String ip) {
        limitEmails(email, ip);
        transaction.executeWithoutResult(status -> users.findByEmail(email)
                .filter(user -> user.status() == AccountStatus.PENDING_VERIFICATION)
                .ifPresent(user -> events.publishEvent(
                        mailer.confirmation(user.id(), email, tokens.issue(user.id(), Purpose.EMAIL_VERIFICATION)))));
    }

    /** Serve também para criar a primeira senha de quem só usa o Google. */
    void requestPasswordReset(String email, String ip) {
        limitEmails(email, ip);
        transaction.executeWithoutResult(status -> users.findByEmail(email)
                .filter(user -> user.status() == AccountStatus.ACTIVE
                        || user.status() == AccountStatus.PENDING_VERIFICATION)
                .ifPresent(user -> events.publishEvent(
                        mailer.passwordReset(user.id(), email, tokens.issue(user.id(), Purpose.PASSWORD_RESET)))));
    }

    /** Devolve a conta, para quem chama encerrar as sessões dela. */
    User resetPassword(String token, String newPassword) {
        // Sem esta consulta, um token inventado faria o servidor calcular um hash caro.
        if (!tokens.isValid(token, Purpose.PASSWORD_RESET)) {
            throw invalidToken();
        }
        String hash = passwords.hash(newPassword);
        return transaction.execute(status -> {
            User user = tokens.consume(token, Purpose.PASSWORD_RESET).flatMap(users::findById)
                    .orElseThrow(AccountService::invalidToken);
            // Quem abriu o link provou que o e-mail é dele: uma conta pendente fica confirmada.
            if (user.status() != AccountStatus.ACTIVE && !users.activate(user.id())) {
                throw invalidToken();
            }
            users.changePassword(user.id(), hash);
            tokens.revokeAll(user.id(), Purpose.PASSWORD_RESET);
            tokens.revokeAll(user.id(), Purpose.EMAIL_VERIFICATION);
            events.publishEvent(mailer.passwordChanged(user.id(), user.email()));
            return user;
        });
    }

    void acceptConsents(UUID userId, List<Consent> consents) {
        requireCurrent(consents);
        transaction.executeWithoutResult(status -> users.addConsents(userId, consents));
    }

    private void requireCurrent(List<Consent> consents) {
        if (!new HashSet<>(consents).equals(new HashSet<>(properties.consents().current()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CONSENT_OUTDATED",
                    "Os termos mudaram. Recarregue a página e aceite a versão atual.");
        }
    }

    private static ApiException invalidToken() {
        return new ApiException(HttpStatus.GONE, "TOKEN_INVALID", "Este link venceu ou já foi usado.");
    }

    private void warnOwner(User owner) {
        events.publishEvent(owner.status() == AccountStatus.PENDING_VERIFICATION
                ? mailer.repeatedWhilePending(owner.id(), owner.email(), tokens.issue(owner.id(), Purpose.EMAIL_VERIFICATION))
                : mailer.alreadyRegistered(owner.id(), owner.email()));
    }

    /** Impede encher a caixa de alguém. O limite por IP é folgado, porque uma turma inteira usa a mesma rede. */
    private void limitEmails(String email, String ip) {
        limiter.register(List.of(Limit.of("mail-email", email, 5), Limit.of("mail-ip", ip, 100)));
    }
}
