package br.com.devquest.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.devquest.content.Question.Accepted;
import br.com.devquest.content.Question.Answer;
import br.com.devquest.content.Question.Blank;
import br.com.devquest.content.Question.BlankAnswer;
import br.com.devquest.content.Question.BlankBody;
import br.com.devquest.content.Question.BlankKey;
import br.com.devquest.content.Question.Body;
import br.com.devquest.content.Question.ChoiceAnswer;
import br.com.devquest.content.Question.ChoiceBody;
import br.com.devquest.content.Question.ChoiceKey;
import br.com.devquest.content.Question.Key;
import br.com.devquest.content.Question.Option;
import br.com.devquest.content.Question.OrderAnswer;
import br.com.devquest.content.Question.OrderBody;
import br.com.devquest.content.Question.OrderKey;
import br.com.devquest.content.Question.Type;
import br.com.devquest.shared.error.ApiException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class GraderTest {

    private static final Body OPTIONS = new ChoiceBody(options("a", "b", "c"));
    private static final Question SINGLE = question(Type.SINGLE_CHOICE, OPTIONS,
            new ChoiceKey(List.of("b"), Map.of("a", "Quase.", "b", "Isso!")));
    private static final Question MULTIPLE = question(Type.MULTIPLE_CHOICE, OPTIONS,
            new ChoiceKey(List.of("a", "c"), Map.of("a", "A está certa.", "b", "B não serve.", "c", " ")));
    private static final Question ORDER = question(Type.ORDER_BLOCKS, new OrderBody(options("1", "2", "3"), null),
            new OrderKey(List.of(List.of("1", "2", "3"), List.of("2", "1", "3"))));

    @Test
    void escolhaUnicaDevolveOComentarioDaMarcada() {
        assertThat(grade(SINGLE, choice("b"))).isEqualTo(new Grader.Result(true, "Isso!"));
        assertThat(grade(SINGLE, choice("a"))).isEqualTo(new Grader.Result(false, "Quase."));
        assertThat(grade(SINGLE, choice("c"))).isEqualTo(new Grader.Result(false, null));
    }

    @Test
    void multiplaExigeTodasAsCertasENenhumaErradaEmQualquerOrdem() {
        assertThat(grade(MULTIPLE, choice("c", "a"))).isEqualTo(new Grader.Result(true, "A está certa."));
        assertThat(grade(MULTIPLE, choice("a", "b", "c")).correct()).isFalse();
        assertThat(grade(MULTIPLE, choice()).correct()).isFalse();
    }

    @Test
    void erroNaMultiplaNaoEntregaQueUmaMarcadaEstaCerta() {
        assertThat(grade(MULTIPLE, choice("a"))).isEqualTo(new Grader.Result(false, null));
        assertThat(grade(MULTIPLE, choice("a", "b"))).isEqualTo(new Grader.Result(false, "B não serve."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"int x", "  int x ", "int   x", "int\tx", "int\u00A0x"})
    void lacunaIgnoraEspacosSobrando(String written) {
        assertThat(blank(true, "int x", written)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"true, Int, int, false", "true, int, int, true", "false, INT, int, true", "false, É, é, true",
            "true, intx, int x, false", "true, '', int, false"})
    void lacunaSoIgnoraMaiusculasQuandoOEditorDeixa(boolean caseSensitive, String written, String accepted,
            boolean correct) {
        assertThat(blank(caseSensitive, accepted, written)).isEqualTo(correct);
    }

    @Test
    void lacunaAceitaAspasEAcentosDoTecladoDoCelular() {
        assertThat(blank(true, "\"oi\"", "\u201Coi\u201D")).isTrue();
        assertThat(blank(true, "'a'", "\u2018a\u2019")).isTrue();
        assertThat(blank(true, "é", "e\u0301")).isTrue();
    }

    @Test
    void cadaLacunaTemVariasRespostasETodasPrecisamEstarCertas() {
        Question question = question(Type.FILL_BLANK,
                new BlankBody("{{1}} {{2}}", "java", List.of(new Blank("1"), new Blank("2"))),
                new BlankKey(Map.of("1", new Accepted(List.of("i++", "i += 1"), true),
                        "2", new Accepted(List.of("fim"), null))));
        assertThat(grade(question, new BlankAnswer(Map.of("1", "i += 1", "2", "fim"))).correct()).isTrue();
        assertThat(grade(question, new BlankAnswer(Map.of("1", "i++", "2", "Fim"))).correct()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"1 2 3, true", "2 1 3, true", "3 2 1, false", "1 3 2, false"})
    void ordenarAceitaMaisDeUmaOrdem(String order, boolean correct) {
        assertThat(grade(ORDER, order(order.split(" "))).correct()).isEqualTo(correct);
    }

    @Test
    void trocarDoisBlocosIguaisNaoEErro() {
        Question question = question(Type.ORDER_BLOCKS, new OrderBody(List.of(new Option("a", "if (x) {"),
                new Option("b", "}"), new Option("c", "}")), "java"), new OrderKey(List.of(List.of("a", "b", "c"))));
        assertThat(grade(question, order("a", "c", "b")).correct()).isTrue();
        assertThat(grade(question, order("b", "a", "c")).correct()).isFalse();
    }

    @ParameterizedTest
    @MethodSource
    void respostaQueNaoCombinaComAQuestaoERecusada(Question question, Answer answer) {
        assertThatThrownBy(() -> Grader.grade(question, answer))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.code()).isEqualTo("ANSWER_SHAPE_INVALID"));
    }

    static Stream<Object[]> respostaQueNaoCombinaComAQuestaoERecusada() {
        Question blank = blankQuestion(true, "x");
        return Stream.of(new Object[][] {
            {SINGLE, null}, {SINGLE, choice()}, {SINGLE, choice("a", "b")}, {SINGLE, choice("z")},
            {SINGLE, order("a", "b", "c")}, {SINGLE, new ChoiceAnswer(null)}, {MULTIPLE, choice("a", "a")},
            {MULTIPLE, new ChoiceAnswer(Arrays.asList("a", null))}, {ORDER, order("1", "2")},
            {ORDER, order("1", "2", "2")}, {ORDER, order("1", "2", "3", "3")}, {ORDER, new OrderAnswer(null)},
            {ORDER, choice("1")}, {blank, new BlankAnswer(Map.of())}, {blank, new BlankAnswer(null)},
            {blank, new BlankAnswer(Map.of("1", "x", "2", "y"))}, {blank, choice("1")}});
    }

    private static Grader.Result grade(Question question, Answer answer) {
        return Grader.grade(question, answer);
    }

    private static boolean blank(boolean caseSensitive, String accepted, String written) {
        return grade(blankQuestion(caseSensitive, accepted), new BlankAnswer(Map.of("1", written))).correct();
    }

    private static Question blankQuestion(boolean caseSensitive, String accepted) {
        return question(Type.FILL_BLANK, new BlankBody("{{1}}", null, List.of(new Blank("1"))),
                new BlankKey(Map.of("1", new Accepted(List.of(accepted), caseSensitive))));
    }

    private static Answer choice(String... ids) {
        return new ChoiceAnswer(List.of(ids));
    }

    private static Answer order(String... ids) {
        return new OrderAnswer(List.of(ids));
    }

    private static List<Option> options(String... ids) {
        return Stream.of(ids).map(id -> new Option(id, "Texto " + id)).toList();
    }

    private static Question question(Type type, Body body, Key key) {
        return new Question(UUID.randomUUID(), type, "?", body, key, null, "Porque sim.", List.of());
    }
}
