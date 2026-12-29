package br.com.devquest.identity;

import java.util.Locale;

final class Emails {

    /** Só ASCII e com domínio completo. Barra também espaço e quebra de linha, que serviriam para forjar cabeçalhos. */
    static final String PATTERN = "[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+";
    static final int MAX_LENGTH = 254;
    static final String INVALID = "Digite um e-mail válido, como ana@exemplo.com.";

    private Emails() {
    }

    /** O banco só aceita e-mail em minúsculas e sem espaços nas pontas. */
    static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
