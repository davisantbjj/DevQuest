package br.com.devquest.content;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Uma leitura indicada no fim da lição. */
public record Reference(
        @NotNull(message = CatalogText.REQUIRED_TEXT)
        @Size(max = 200, message = "Use até 200 letras.")
        String title,

        @NotNull(message = CatalogText.REQUIRED_TEXT)
        @Pattern(regexp = "|(?i)https?://\\S+", message = "Comece com https:// e não use espaços.")
        @Size(max = 2000, message = "O endereço é longo demais.")
        String url) {

    public Reference {
        title = CatalogText.strip(title);
        url = CatalogText.strip(url);
    }
}
