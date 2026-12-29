package br.com.devquest.identity;

import java.util.UUID;

/** O hash da senha é nulo em contas que só usam o Google (parte 2). */
record User(UUID id, String name, String email, String passwordHash, AccountStatus status) {

    @Override
    public String toString() {
        return "User[id=" + id + "]";
    }
}
