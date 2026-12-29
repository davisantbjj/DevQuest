package br.com.devquest.identity;

import br.com.devquest.shared.error.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

    private final UserRepository users;
    private final IdentityProperties properties;

    MeController(UserRepository users, IdentityProperties properties) {
        this.users = users;
        this.properties = properties;
    }

    @GetMapping("/api/v1/me")
    Me me(Authentication authentication) {
        return users.findById(UUID.fromString(authentication.getName()))
                .filter(user -> user.status() == AccountStatus.ACTIVE)
                .map(this::describe)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Entre de novo para continuar."));
    }

    Me describe(User user) {
        List<Consent> pending = new ArrayList<>(properties.consents().current());
        pending.removeAll(users.consentsOf(user.id()));
        return new Me(user.id(), user.name(), user.email(), users.rolesOf(user.id()), user.passwordHash() != null,
                false, null, pending);
    }
}
