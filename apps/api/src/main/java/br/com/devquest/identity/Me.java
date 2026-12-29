package br.com.devquest.identity;

import java.util.List;
import java.util.UUID;

/** Usuário atual ({@code Me} no openapi.yaml). Perfil e Google chegam na parte 2. */
record Me(
        UUID id,
        String name,
        String email,
        List<Role> roles,
        boolean hasPassword,
        boolean googleLinked,
        Object profile,
        List<Consent> pendingConsents) {
}
