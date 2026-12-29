package br.com.devquest.identity;

import jakarta.validation.constraints.NotNull;

/** Um documento legal em uma versão. */
record Consent(@NotNull ConsentDocument document, @NotNull String version) {
}
