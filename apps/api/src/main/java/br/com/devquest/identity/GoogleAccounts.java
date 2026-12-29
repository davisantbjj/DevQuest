package br.com.devquest.identity;

import br.com.devquest.identity.VerificationTokens.Purpose;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Encontra, liga ou cria a conta de quem entrou pelo Google (docs/uml/antes-mvp/13-sequencia-google.svg). */
@Service
class GoogleAccounts {

    /** Quem o Google diz que é. O {@code subject} nunca muda; o e-mail pode mudar. */
    record GoogleUser(String subject, String email, boolean emailVerified, String name) {

        @Override
        public String toString() {
            return "GoogleUser[***]";
        }
    }

    /** O motivo vai no endereço da tela de login, que mostra o texto. */
    static class RefusedException extends RuntimeException {

        RefusedException(String reason) {
            super(reason);
        }
    }

    private final UserRepository users;
    private final VerificationTokens tokens;
    private final AccountMailer mailer;
    private final ApplicationEventPublisher events;

    GoogleAccounts(UserRepository users, VerificationTokens tokens, AccountMailer mailer,
            ApplicationEventPublisher events) {
        this.users = users;
        this.tokens = tokens;
        this.mailer = mailer;
        this.events = events;
    }

    @Transactional
    public User signIn(GoogleUser google) {
        Optional<User> known = users.findIdByGoogle(google.subject()).flatMap(users::findById);
        if (known.isPresent()) {
            return requireActive(known.get());
        }
        // Sem e-mail confirmado pelo Google, qualquer um poderia tomar a conta de outra pessoa.
        String email = Emails.normalize(google.email());
        if (email == null || email.isEmpty() || !google.emailVerified()) {
            throw new RefusedException("google-email");
        }

        String name = displayName(google.name());
        Optional<UUID> created = users.insertActive(name, email);
        created.ifPresent(id -> users.addRole(id, Role.STUDENT));
        User user = users.lockByEmail(email).orElseThrow();
        if (user.status() == AccountStatus.PENDING_VERIFICATION) {
            users.claimPending(user.id(), name);
            tokens.revokeAll(user.id(), Purpose.EMAIL_VERIFICATION);
            tokens.revokeAll(user.id(), Purpose.PASSWORD_RESET);
        } else {
            requireActive(user);
        }
        boolean alreadyLinked = users.hasGoogle(user.id());
        if (!users.linkGoogle(user.id(), google.subject())) {
            throw new RefusedException("google-outra-conta");
        }
        if (user.status() == AccountStatus.ACTIVE && created.isEmpty() && !alreadyLinked) {
            events.publishEvent(mailer.googleLinked(user.id(), email));
        }
        return users.findById(user.id()).orElseThrow();
    }

    private static User requireActive(User user) {
        if (user.status() != AccountStatus.ACTIVE) {
            throw new RefusedException("google-bloqueada");
        }
        return user;
    }

    /** O Google pode não mandar um nome que caiba nas nossas regras; a pessoa troca no perfil. */
    private static String displayName(String name) {
        String clean = name == null ? "" : name.replaceAll("\\p{Cntrl}", " ").strip();
        if (clean.length() > PersonName.MAX_LENGTH) {
            clean = clean.substring(0, PersonName.MAX_LENGTH).strip();
        }
        return clean.length() < 2 ? "Estudante" : clean;
    }
}
