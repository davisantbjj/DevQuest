package br.com.devquest.shared;

import java.text.Normalizer;
import java.util.Locale;

/** Busca que ignora maiúsculas e acentos: "logica" acha "Lógica". */
public final class SearchText {

    private SearchText() {
    }

    /** O que a pessoa digitou, sem maiúsculas nem acentos e com os curingas do LIKE neutralizados. */
    public static String pattern(String text) {
        String plain = Normalizer.normalize(text.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        return "%" + plain.replaceAll("([\\\\%_])", "\\\\$1") + "%";
    }

    /** O mesmo do lado do banco, para comparar com LIKE. A expressão vem do código, nunca do pedido. */
    public static String plain(String expression) {
        return "translate(lower(" + expression + "), 'áàâãäéèêëíìîïóòôõöúùûüçñ', 'aaaaaeeeeiiiiooooouuuucn')";
    }
}
