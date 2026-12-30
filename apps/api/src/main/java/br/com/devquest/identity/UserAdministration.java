package br.com.devquest.identity;

import br.com.devquest.shared.error.ApiException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Mudanças que um administrador faz na conta de alguém. Cada uma encerra as sessões da pessoa, para valer na hora. */
@Service
public class UserAdministration {

    private final UserRepository users;
    private final Sessions sessions;
    private final ApplicationEventPublisher events;
    private final TransactionOperations transaction;

    UserAdministration(UserRepository users, Sessions sessions, ApplicationEventPublisher events,
            TransactionOperations transaction) {
        this.users = users;
        this.sessions = sessions;
        this.events = events;
        this.transaction = transaction;
    }

    /** Todos continuam alunos, mesmo quem só cuida do conteúdo. */
    public void setRoles(UUID actor, UUID id, Collection<Role> chosen) {
        TreeSet<Role> roles = new TreeSet<>(chosen);
        roles.add(Role.STUDENT);
        boolean changed = Boolean.TRUE.equals(transaction.execute(status -> {
            confirmed(id);
            List<Role> before = users.rolesOf(id);
            if (before.equals(List.copyOf(roles))) {
                return false;
            }
            if (before.contains(Role.ADMIN) && !roles.contains(Role.ADMIN)) {
                users.requireAnotherAdmin(id);
            }
            users.replaceRoles(id, roles);
            events.publishEvent(new AccountChanged(actor, "USER_ROLES_CHANGED", id,
                    Map.of("before", before, "after", roles)));
            return true;
        }));
        // Só depois da transação: antes, um login no meio do caminho abriria uma sessão com os papéis antigos.
        if (changed) {
            sessions.closeAll(id);
        }
    }

    public void setBlocked(UUID actor, UUID id, boolean blocked, String reason) {
        AccountStatus target = blocked ? AccountStatus.BLOCKED : AccountStatus.ACTIVE;
        transaction.executeWithoutResult(status -> {
            if (confirmed(id).status() == target) {
                return;
            }
            if (blocked) {
                users.requireAnotherAdmin(id);
            }
            users.changeStatus(id, target);
            events.publishEvent(new AccountChanged(actor, blocked ? "USER_BLOCKED" : "USER_UNBLOCKED", id,
                    Map.of("reason", reason)));
        });
        if (blocked) {
            sessions.closeAll(id);
        }
    }

    /**
     * Segura a conta até o fim da transação. Uma conta pendente fica de fora: o cadastro pode ser de um estranho, e o
     * papel esperaria por quem confirmasse o e-mail.
     */
    private User confirmed(UUID id) {
        users.lockAdmins();
        User user = users.lockById(id).filter(found -> found.status() != AccountStatus.DELETED)
                .orElseThrow(ApiException::notFound);
        if (user.status() == AccountStatus.PENDING_VERIFICATION) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "EMAIL_NOT_VERIFIED",
                    "Esta pessoa ainda não confirmou o e-mail.");
        }
        return user;
    }
}
