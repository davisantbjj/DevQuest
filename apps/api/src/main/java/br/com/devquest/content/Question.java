package br.com.devquest.content;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Uma questão da lição, com o gabarito. Nunca vai inteira para o aluno: body pode ir, answerKey e explanation só
 * depois da resposta. O rascunho pode ter textos vazios; QuestionRules diz o que falta e o que não combina.
 * body e answerKey são gravados como JSON: mudar um nome aqui exige migrar o que já está no banco.
 *
 * @param questionKey igual em todas as versões da mesma questão; quem cria a questão pode escolher
 */
public record Question(
        UUID questionKey,

        @NotNull(message = CatalogText.REQUIRED_OPTION) Type type,

        @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = MAX_LONG, message = LONG) @Markdown String prompt,

        @NotNull(message = CatalogText.REQUIRED_TEXT) @Valid Body body,

        @NotNull(message = CatalogText.REQUIRED_TEXT) @Valid Key answerKey,

        @Size(max = MAX_SHORT, message = SHORT) @Markdown String hint,

        @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = MAX_LONG, message = LONG) @Markdown
        String explanation,

        @NotNull(message = CatalogText.REQUIRED_TEXT)
        @Size(max = 10, message = "Uma questão pode ter até 10 habilidades.")
        List<@NotNull UUID> skillIds) {

    static final int MAX_LONG = 5000;
    static final int MAX_SHORT = 1000;
    static final String LONG = "Use até 5.000 letras.";
    static final String SHORT = "Use até 1.000 letras.";
    private static final String ID = "[A-Za-z0-9-]{1,40}";
    private static final String INVALID_ID = "Código inválido.";
    private static final String TOO_MANY = "Itens demais.";

    public Question {
        hint = hint == null || hint.isBlank() ? null : hint;
    }

    public enum Type {
        SINGLE_CHOICE,
        MULTIPLE_CHOICE,
        FILL_BLANK,
        ORDER_BLOCKS
    }

    /** Uma alternativa ou um bloco de ordenar. */
    record Option(
            @NotNull(message = INVALID_ID) @Pattern(regexp = ID, message = INVALID_ID) String id,
            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = MAX_SHORT, message = SHORT) String content) {
    }

    /** O que o aluno vê para responder. O formato é reconhecido pelos campos, porque type fica na questão. */
    @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
    @JsonSubTypes({
            @JsonSubTypes.Type(ChoiceBody.class),
            @JsonSubTypes.Type(BlankBody.class),
            @JsonSubTypes.Type(OrderBody.class)})
    public sealed interface Body {
    }

    record ChoiceBody(
            @NotNull(message = CatalogText.REQUIRED_TEXT)
            @Size(max = 10, message = "Use até 10 alternativas.")
            List<@NotNull @Valid Option> options) implements Body {
    }

    /** Cada lacuna é marcada no texto com o número dela, como {{1}}. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record BlankBody(
            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = MAX_LONG, message = LONG) String template,
            @Pattern(regexp = ContentBlock.LANGUAGE, message = CatalogText.REQUIRED_OPTION) String language,
            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = 20, message = "Use até 20 lacunas.")
            List<@NotNull @Valid Blank> blanks) implements Body {
    }

    record Blank(
            @NotNull(message = INVALID_ID) @Pattern(regexp = "[1-9][0-9]?", message = INVALID_ID) String id) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OrderBody(
            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = 20, message = "Use até 20 blocos.")
            List<@NotNull @Valid Option> blocks,
            @Pattern(regexp = ContentBlock.LANGUAGE, message = CatalogText.REQUIRED_OPTION) String language)
            implements Body {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
    @JsonSubTypes({
            @JsonSubTypes.Type(ChoiceKey.class),
            @JsonSubTypes.Type(BlankKey.class),
            @JsonSubTypes.Type(OrderKey.class)})
    sealed interface Key {
    }

    record ChoiceKey(
            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = 10, message = TOO_MANY)
            List<@NotNull String> correctOptionIds,
            @Size(max = 10, message = TOO_MANY)
            Map<String, @NotNull @Size(max = MAX_SHORT, message = SHORT) String> feedbackByOption) implements Key {

        ChoiceKey {
            feedbackByOption = feedbackByOption == null ? Map.of() : feedbackByOption;
        }
    }

    record BlankKey(
            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = 20, message = TOO_MANY)
            Map<String, @NotNull @Valid Accepted> blanks) implements Key {
    }

    /** Sem caseSensitive, "Int" e "int" são diferentes, como no código. */
    record Accepted(
            @NotNull(message = CatalogText.REQUIRED_TEXT)
            @Size(max = 20, message = "Use até 20 respostas por lacuna.")
            List<@NotNull @Size(max = 200, message = "Cada resposta pode ter até 200 letras.") String> accepted,
            Boolean caseSensitive) {

        Accepted {
            caseSensitive = caseSensitive == null || caseSensitive;
        }
    }

    record OrderKey(
            @NotNull(message = CatalogText.REQUIRED_TEXT) @Size(max = 20, message = "Use até 20 ordens aceitas.")
            List<@NotNull @Size(max = 20, message = TOO_MANY) List<@NotNull String>> acceptedOrders) implements Key {
    }

    /** A resposta do aluno, no formato da questão. */
    @JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
    @JsonSubTypes({
            @JsonSubTypes.Type(ChoiceAnswer.class),
            @JsonSubTypes.Type(BlankAnswer.class),
            @JsonSubTypes.Type(OrderAnswer.class)})
    public sealed interface Answer {
    }

    record ChoiceAnswer(@Size(max = 10, message = TOO_MANY) List<String> optionIds) implements Answer {
    }

    record BlankAnswer(
            @Size(max = 20, message = TOO_MANY)
            Map<String, @Size(max = 200, message = "Cada resposta pode ter até 200 letras.") String> blanks) implements Answer {
    }

    record OrderAnswer(@Size(max = 20, message = TOO_MANY) List<String> order) implements Answer {
    }
}
