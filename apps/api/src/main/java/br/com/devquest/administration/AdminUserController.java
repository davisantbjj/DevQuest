package br.com.devquest.administration;

import br.com.devquest.administration.AuditLog.AuditPage;
import br.com.devquest.administration.AuditLog.Filter;
import br.com.devquest.administration.UserDirectory.AdminUser;
import br.com.devquest.administration.UserDirectory.AdminUserPage;
import br.com.devquest.identity.Role;
import br.com.devquest.identity.UserAdministration;
import br.com.devquest.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Usuários e auditoria no painel, só para administradores. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
class AdminUserController {

    private final UserDirectory directory;
    private final UserAdministration administration;
    private final AuditLog audit;

    AdminUserController(UserDirectory directory, UserAdministration administration, AuditLog audit) {
        this.directory = directory;
        this.administration = administration;
        this.audit = audit;
    }

    record RolesRequest(@NotNull @Size(max = 10) List<@NotNull Role> roles) {
    }

    record BlockRequest(
            @NotNull Boolean blocked,
            @NotNull(message = REASON) @Size(max = 500, message = "Use até 500 letras.") String reason) {

        private static final String REASON = "Escreva o motivo.";

        BlockRequest {
            reason = reason == null ? null : reason.strip();
        }
    }

    @GetMapping("/users")
    AdminUserPage users(@RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return directory.find(q, page, size);
    }

    @GetMapping("/users/{id}")
    AdminUser user(@PathVariable UUID id) {
        return directory.get(id);
    }

    @PutMapping("/users/{id}/roles")
    AdminUser setRoles(@PathVariable UUID id, @Valid @RequestBody RolesRequest body, Authentication actor) {
        administration.setRoles(UUID.fromString(actor.getName()), id, body.roles());
        return directory.get(id);
    }

    /** O motivo é obrigatório só para bloquear. */
    @PutMapping("/users/{id}/block")
    AdminUser setBlocked(@PathVariable UUID id, @Valid @RequestBody BlockRequest body, Authentication actor) {
        if (body.blocked() && body.reason().isEmpty()) {
            throw ApiException.invalidField("reason", BlockRequest.REASON);
        }
        administration.setBlocked(UUID.fromString(actor.getName()), id, body.blocked(), body.reason());
        return directory.get(id);
    }

    @GetMapping("/audit-logs")
    AuditPage auditLogs(@RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) @Size(max = 50) String targetType,
            @RequestParam(required = false) UUID targetId, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return audit.find(new Filter(actorId, targetType, targetId), page, size);
    }
}
