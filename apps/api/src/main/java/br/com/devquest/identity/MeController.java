package br.com.devquest.identity;

import br.com.devquest.shared.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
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
    private final OwnData ownData;
    private final Sessions sessions;

    MeController(UserRepository users, ProfileRepository profiles, AccountService accounts,
            IdentityProperties properties, OwnData ownData, Sessions sessions) {
        this.ownData = ownData;
        this.sessions = sessions;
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

    record DeleteAccountRequest(
            @NotNull(message = CONFIRMATION)
            @Pattern(regexp = "EXCLUIR", message = CONFIRMATION)
            String confirmation,

            @Size(max = Passwords.MAX_LENGTH, message = "Senha incorreta.")
            String password) {

        private static final String CONFIRMATION = "Digite EXCLUIR, em letras maiúsculas.";

        @Override
        public String toString() {
            return "DeleteAccountRequest[***]";
        }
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

    @GetMapping("/export")
    ResponseEntity<Map<String, Object>> export(Authentication authentication) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"devquest-meus-dados.json\"")
                .body(ownData.export(current(authentication).id()));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@Valid @RequestBody DeleteAccountRequest body, Authentication authentication,
            HttpServletRequest request, HttpServletResponse response) {
        User user = current(authentication);
        ownData.delete(user, body.password());
        sessions.closeAll(user.id());
        sessions.close(request, response);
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
