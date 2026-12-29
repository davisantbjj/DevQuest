package br.com.devquest.content;

import br.com.devquest.content.Question.Accepted;
import br.com.devquest.content.Question.Answer;
import br.com.devquest.content.Question.BlankAnswer;
import br.com.devquest.content.Question.BlankKey;
import br.com.devquest.content.Question.ChoiceAnswer;
import br.com.devquest.content.Question.ChoiceBody;
import br.com.devquest.content.Question.ChoiceKey;
import br.com.devquest.content.Question.Option;
import br.com.devquest.content.Question.OrderAnswer;
import br.com.devquest.content.Question.OrderBody;
import br.com.devquest.content.Question.OrderKey;
import br.com.devquest.shared.error.ApiException;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;

/** Corrige uma resposta. Não usa banco nem rede: a mesma resposta tem sempre o mesmo resultado. */
final class Grader {

    private Grader() {
    }

    /** @param feedback do que o aluno marcou, ou null; não revela as alternativas certas que faltaram */
    record Result(boolean correct, String feedback) {
    }

    static Result grade(Question question, Answer answer) {
        return switch (answer) {
            case ChoiceAnswer choice when question.body() instanceof ChoiceBody body
                    && question.answerKey() instanceof ChoiceKey key ->
                    choice(question.type(), body, key, choice.optionIds());
            case BlankAnswer blank when question.answerKey() instanceof BlankKey key ->
                    new Result(blanks(key, blank.blanks()), null);
            case OrderAnswer order when question.body() instanceof OrderBody body
                    && question.answerKey() instanceof OrderKey key ->
                    new Result(order(body, key, order.order()), null);
            case null, default -> throw invalidShape();
        };
    }

    private static Result choice(Question.Type type, ChoiceBody body, ChoiceKey key, List<String> chosen) {
        List<String> options = body.options().stream().map(Option::id).toList();
        requireShape(chosen != null && options.containsAll(chosen) && new HashSet<>(chosen).size() == chosen.size()
                && (type == Question.Type.MULTIPLE_CHOICE || chosen.size() == 1));
        boolean correct = new HashSet<>(chosen).equals(new HashSet<>(key.correctOptionIds()));
        String feedback = options.stream()
                // Em um erro, comentar uma alternativa certa entregaria parte do gabarito.
                .filter(id -> chosen.contains(id) && key.correctOptionIds().contains(id) == correct)
                .map(key.feedbackByOption()::get)
                .filter(text -> text != null && !text.isBlank())
                .collect(Collectors.joining("\n\n"));
        return new Result(correct, feedback.isEmpty() ? null : feedback);
    }

    private static boolean blanks(BlankKey key, Map<String, String> written) {
        requireShape(written != null && written.keySet().equals(key.blanks().keySet())
                && written.values().stream().allMatch(Objects::nonNull));
        return key.blanks().entrySet().stream()
                .allMatch(blank -> accepts(blank.getValue(), written.get(blank.getKey())));
    }

    private static boolean accepts(Accepted blank, String written) {
        String answer = normalize(written);
        return blank.accepted().stream().map(Grader::normalize)
                .anyMatch(accepted -> blank.caseSensitive()
                        ? accepted.equals(answer) : accepted.equalsIgnoreCase(answer));
    }

    /**
     * Espaços nas pontas e repetidos não contam, e as aspas curvas que o teclado do celular põe valem como as retas.
     * O resto conta: onde "x=1" e "x = 1" servem, o editor cadastra as duas.
     */
    static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC)
                .replaceAll("[\u201C\u201D]", "\"").replaceAll("[\u2018\u2019]", "'")
                .replaceAll("(?U)\\s+", " ").strip();
    }

    /** Compara os textos, e não os códigos: trocar entre si dois blocos iguais, como dois "}", não é erro. */
    private static boolean order(OrderBody body, OrderKey key, List<String> order) {
        Map<String, String> contents = body.blocks().stream()
                .collect(Collectors.toMap(Option::id, Option::content));
        requireShape(order != null && order.size() == contents.size()
                && new HashSet<>(order).equals(contents.keySet()));
        Function<List<String>, List<String>> texts = ids -> ids.stream().map(contents::get).toList();
        return key.acceptedOrders().stream().map(texts).anyMatch(texts.apply(order)::equals);
    }

    private static void requireShape(boolean valid) {
        if (!valid) {
            throw invalidShape();
        }
    }

    private static ApiException invalidShape() {
        return new ApiException(HttpStatus.BAD_REQUEST, "ANSWER_SHAPE_INVALID",
                "A resposta não combina com a questão. Recarregue a página e responda de novo.");
    }
}
