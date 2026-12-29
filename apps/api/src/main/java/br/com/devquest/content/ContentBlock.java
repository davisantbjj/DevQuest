package br.com.devquest.content;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Um pedaço da lição. O rascunho pode ter blocos vazios; LessonVersions cobra o preenchimento ao enviar para revisão.
 * É gravado como JSON: mudar um nome aqui exige migrar o que já está no banco.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = ContentBlock.Text.class, name = "TEXT"),
        @JsonSubTypes.Type(value = ContentBlock.Code.class, name = "CODE"),
        @JsonSubTypes.Type(value = ContentBlock.Image.class, name = "IMAGE"),
        @JsonSubTypes.Type(value = ContentBlock.Callout.class, name = "CALLOUT")})
public sealed interface ContentBlock {

    int MAX_TEXT = 20_000;
    int MAX_CAPTION = 300;
    String LANGUAGE = "[a-z0-9+#-]{1,30}";
    String LONG_TEXT = "Cada bloco precisa ter até 20.000 letras. Divida o texto em mais blocos.";
    String LONG_CAPTION = "Use até 300 letras.";

    record Text(
            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = MAX_TEXT, message = LONG_TEXT) @Markdown
            String markdown) implements ContentBlock {
    }

    record Code(
            @NotNull(message = CatalogText.REQUIRED_OPTION)
            @Pattern(regexp = LANGUAGE, message = CatalogText.REQUIRED_OPTION)
            String language,

            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = MAX_TEXT, message = LONG_TEXT) String code,

            @Size(max = MAX_CAPTION, message = LONG_CAPTION) String caption) implements ContentBlock {

        public Code {
            caption = CatalogText.stripToEmpty(caption);
        }
    }

    /** O endereço é sempre refeito a partir do código da imagem: o que vier no pedido é ignorado. */
    record Image(
            @NotNull(message = "Envie a imagem ou remova este bloco.") UUID assetId,
            String url,
            @Size(max = MAX_CAPTION, message = LONG_CAPTION) String altText,
            @Size(max = MAX_CAPTION, message = LONG_CAPTION) String caption) implements ContentBlock {

        public Image {
            url = assetId == null ? "" : Assets.url(assetId);
            altText = CatalogText.stripToEmpty(altText);
            caption = CatalogText.stripToEmpty(caption);
        }
    }

    record Callout(
            @NotNull(message = CatalogText.REQUIRED_OPTION) Tone tone,

            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = MAX_TEXT, message = LONG_TEXT) @Markdown
            String markdown) implements ContentBlock {
    }

    enum Tone {
        INFO,
        TIP,
        WARNING
    }
}
