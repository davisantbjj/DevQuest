package br.com.devquest.identity;

import br.com.devquest.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** O que a pessoa conectada vê e muda na própria conta. */
@RestController
@RequestMapping("/api/v1/me")
class MeController {

    private final UserRepository users;
    private final ProfileRepository profiles;
    private final AccountService accounts;
    private final IdentityProperties properties;

    MeController(UserRepository users, ProfileRepository profiles, AccountService accounts,
            IdentityProperties properties) {
        this.users = users;
        this.profiles = profiles;
        this.accounts = accounts;
        this.properties = properties;
    }

    record UpdateMeRequest(@PersonName String name) {

        UpdateMeRequest {
            name = name == null ? null : name.strip();
        }
    }

    record ConsentsRequest(@NotNull @Size(min = 2, max = 2) List<@NotNull @Valid Consent> consents) {
    }

    @GetMapping
    Me me(Authentication authentication) {
        return describe(current(authentication));
    }

    @PatchMapping
    Me rename(@Valid @RequestBody UpdateMeRequest body, Authentication authentication) {
        UUID id = current(authentication).id();
        users.rename(id, body.name());
        return me(authentication);
    }

    @PutMapping("/profile")
    Profile saveProfile(@Valid @RequestBody Profile body, Authentication authentication) {
        UUID id = current(authentication).id();
        profiles.save(id, body);
        return body;
    }

    @PostMapping("/consents")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void acceptConsents(@Valid @RequestBody ConsentsRequest body, Authentication authentication) {
        accounts.acceptConsents(current(authentication).id(), body.consents());
    }

    Me describe(User user) {
        List<Consent> pending = new ArrayList<>(properties.consents().current());
        pending.removeAll(users.consentsOf(user.id()));
        return new Me(user.id(), user.name(), user.email(), users.rolesOf(user.id()), user.passwordHash() != null,
                users.hasGoogle(user.id()), profiles.find(user.id()).orElse(null), pending);
    }

    private User current(Authentication authentication) {
        return users.findById(UUID.fromString(authentication.getName()))
                .filter(user -> user.status() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Entre de novo para continuar."));
    }
}
