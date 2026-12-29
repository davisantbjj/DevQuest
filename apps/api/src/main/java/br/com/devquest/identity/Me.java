package br.com.devquest.identity;

import java.util.List;
import java.util.UUID;

/** Usuário atual ({@code Me} no openapi.yaml). */
record Me(
        UUID id,
        String name,
        String email,
        List<Role> roles,
        boolean hasPassword,
        boolean googleLinked,
        Profile profile,
        List<Consent> pendingConsents) {
}
