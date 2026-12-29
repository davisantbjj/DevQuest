package br.com.devquest.content;

import br.com.devquest.shared.error.ApiException;
import java.text.Normalizer;
import java.util.Locale;
import org.springframework.http.HttpStatus;

/** Regras dos textos do catálogo, iguais para áreas, trilhas, jornadas, módulos e unidades. */
final class CatalogText {

    static final String SLUG = "[a-z0-9]+(-[a-z0-9]+)*";
    static final int MAX_SLUG = 80;
    static final int MAX_TITLE = 160;
    static final int MAX_DESCRIPTION = 2000;

    static final String INVALID_SLUG = "Use só letras minúsculas sem acento, números e hífen entre as palavras.";
    static final String INVALID_TITLE = "Escreva um título de até 160 letras.";
    static final String LONG_DESCRIPTION = "A descrição precisa ter até 2.000 letras.";
    static final String REQUIRED_OPTION = "Escolha uma opção.";
    static final String REQUIRED_TEXT = "Preencha este campo.";

    private CatalogText() {
    }

    static String strip(String text) {
        return text == null ? null : text.strip();
    }

    static String stripToEmpty(String text) {
        return text == null ? "" : text.strip();
    }

    /** Tira maiúsculas e acentos, para "logica" achar "Lógica", e neutraliza os curingas do LIKE. */
    static String searchPattern(String text) {
        String plain = Normalizer.normalize(text.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        return "%" + plain.replaceAll("([\\\\%_])", "\\\\$1") + "%";
    }

    static ApiException slugTaken() {
        return new ApiException(HttpStatus.CONFLICT, "SLUG_TAKEN", "Este endereço já está em uso. Escolha outro.");
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Este item não existe mais.");
    }
}
