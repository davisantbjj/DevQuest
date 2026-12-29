package br.com.devquest.content;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MarkdownTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @ParameterizedTest
    @ValueSource(strings = {
            "", "Texto com **negrito**, *itálico* e `<p>código</p>`.", "```\n<script>alert(1)</script>\n```",
            "a < b e b > a", "1 <= 2", "[site](https://exemplo.com) e [e-mail](mailto:a@exemplo.com)",
            "- um\n- dois", "| a | b |\n|---|---|\n| 1 | 2 |"})
    void aceitaMarkdownComum(String text) {
        assertThat(problem(text)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<script>alert(1)</script>", "texto <b>forte</b>", "<img src=x onerror=alert(1)>", "<!-- nota -->",
            "| <i>a</i> |\n|---|", "- item\n\n  <div>\n  oi\n  </div>"})
    void recusaHtml(String text) {
        assertThat(problem(text)).startsWith("HTML não é aceito.");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[x](javascript:alert(1))", "[x](JavaScript:alert(1))", "[x](java&#115;cript:alert(1))",
            "[x](data:text/html,oi)", "[x][r]\n\n[r]: javascript:alert(1)", "[x](/painel)", "**[x](vbscript:a)**"})
    void recusaLinkPerigoso(String text) {
        assertThat(problem(text)).startsWith("Os links precisam começar");
    }

    @Test
    void imagemSoEmBlocoProprio() {
        assertThat(problem("![gato](https://exemplo.com/gato.png)")).contains("bloco de imagem");
    }

    private static String problem(String text) {
        return VALIDATOR.validate(new ContentBlock.Text(text)).stream().findFirst()
                .map(violation -> violation.getMessage()).orElse(null);
    }
}
