package br.com.devquest.content;

import br.com.devquest.content.Question.Blank;
import br.com.devquest.content.Question.BlankBody;
import br.com.devquest.content.Question.BlankKey;
import br.com.devquest.content.Question.ChoiceBody;
import br.com.devquest.content.Question.ChoiceKey;
import br.com.devquest.content.Question.Option;
import br.com.devquest.content.Question.OrderBody;
import br.com.devquest.content.Question.OrderKey;
import br.com.devquest.shared.error.FieldProblem;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/**
 * As regras entre a questão e o gabarito. mismatches barra o salvamento, porque o gabarito não teria sentido;
 * missing só barra o envio para revisão, porque o rascunho pode estar pela metade.
 */
final class QuestionRules {

    private static final Pattern MARKER = Pattern.compile("\\{\\{([1-9][0-9]?)}}");

    private final String path;
    private final List<FieldProblem> problems = new ArrayList<>();

    private QuestionRules(String path) {
        this.path = path;
    }

    static List<FieldProblem> mismatches(List<Question> questions) {
        List<FieldProblem> problems = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            QuestionRules rules = new QuestionRules("questions[" + i + "].");
            rules.match(questions.get(i));
            problems.addAll(rules.problems);
        }
        return problems;
    }

    static List<FieldProblem> missing(List<Question> questions) {
        List<FieldProblem> problems = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            QuestionRules rules = new QuestionRules("questions[" + i + "].");
            rules.complete(questions.get(i));
            problems.addAll(rules.problems);
        }
        return problems;
    }

    private void match(Question question) {
        switch (question.type()) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE -> {
                if (question.body() instanceof ChoiceBody body && question.answerKey() instanceof ChoiceKey key) {
                    matchChoice(question.type(), body, key);
                } else {
                    wrongFormat();
                }
            }
            case FILL_BLANK -> {
                if (question.body() instanceof BlankBody body && question.answerKey() instanceof BlankKey key) {
                    matchBlanks(body, key);
                } else {
                    wrongFormat();
                }
            }
            case ORDER_BLOCKS -> {
                if (question.body() instanceof OrderBody body && question.answerKey() instanceof OrderKey key) {
                    matchOrder(body, key);
                } else {
                    wrongFormat();
                }
            }
        }
    }

    private void matchChoice(Question.Type type, ChoiceBody body, ChoiceKey key) {
        List<String> options = ids(body.options());
        requireUnique("body.options", options);
        requireUnique("answerKey.correctOptionIds", key.correctOptionIds());
        if (!options.containsAll(key.correctOptionIds())) {
            add("answerKey.correctOptionIds", "O gabarito aponta uma alternativa que não existe.");
        }
        if (type == Question.Type.SINGLE_CHOICE && key.correctOptionIds().size() > 1) {
            add("answerKey.correctOptionIds", "Esta questão aceita uma única alternativa certa.");
        }
        if (!options.containsAll(key.feedbackByOption().keySet())) {
            add("answerKey.feedbackByOption", "Há um comentário para uma alternativa que não existe.");
        }
    }

    private void matchBlanks(BlankBody body, BlankKey key) {
        List<String> blanks = body.blanks().stream().map(Blank::id).toList();
        requireUnique("body.blanks", blanks);
        if (!new HashSet<>(blanks).equals(new HashSet<>(markers(body)))) {
            add("body.template", "As lacunas marcadas no texto são diferentes das cadastradas.");
        }
        if (!key.blanks().keySet().equals(new HashSet<>(blanks))) {
            add("answerKey.blanks", "O gabarito precisa ter uma resposta para cada lacuna.");
        }
    }

    private void matchOrder(OrderBody body, OrderKey key) {
        List<String> blocks = ids(body.blocks());
        requireUnique("body.blocks", blocks);
        if (key.acceptedOrders().isEmpty()) {
            add("answerKey.acceptedOrders", "Diga ao menos uma ordem certa.");
        }
        Set<String> all = new HashSet<>(blocks);
        for (int i = 0; i < key.acceptedOrders().size(); i++) {
            List<String> order = key.acceptedOrders().get(i);
            if (order.size() != blocks.size() || !new HashSet<>(order).equals(all)) {
                add("answerKey.acceptedOrders[" + i + "]", "Cada ordem precisa ter todos os blocos, uma vez cada.");
            }
        }
    }

    private void complete(Question question) {
        requireText("prompt", question.prompt());
        switch (question.body()) {
            case ChoiceBody body -> {
                requireOptions("body.options", body.options(), "Escreva ao menos duas alternativas.");
                Set<String> seen = new HashSet<>();
                for (int i = 0; i < body.options().size(); i++) {
                    String content = body.options().get(i).content().strip();
                    if (!content.isEmpty() && !seen.add(content)) {
                        add("body.options[" + i + "].content", "Esta alternativa é igual a outra.");
                    }
                }
            }
            case BlankBody body -> completeTemplate(body);
            case OrderBody body -> {
                requireOptions("body.blocks", body.blocks(), "Escreva ao menos dois blocos.");
                if (body.blocks().size() > 1 && body.blocks().stream().map(Option::content).distinct().count() == 1
                        && !body.blocks().getFirst().content().isBlank()) {
                    add("body.blocks", "Os blocos são todos iguais: não há o que ordenar.");
                }
            }
        }
        switch (question.answerKey()) {
            case ChoiceKey key -> {
                if (key.correctOptionIds().isEmpty()) {
                    add("answerKey.correctOptionIds", "Marque a resposta certa.");
                }
            }
            case BlankKey key -> key.blanks().forEach((id, blank) -> {
                if (blank.accepted().stream().allMatch(String::isBlank)) {
                    add("answerKey.blanks[" + id + "].accepted", "Escreva ao menos uma resposta certa.");
                }
            });
            // matchOrder já garante uma ordem inteira.
            case OrderKey _ -> {
            }
        }
        requireText("explanation", question.explanation());
    }

    private void completeTemplate(BlankBody body) {
        List<String> markers = markers(body);
        if (body.template().isBlank()) {
            requireText("body.template", body.template());
        } else if (markers.isEmpty()) {
            add("body.template", "Marque ao menos uma lacuna, como {{1}}.");
        } else if (new HashSet<>(markers).size() < markers.size()) {
            add("body.template", "Cada lacuna só pode aparecer uma vez. Use um número diferente para cada uma.");
        }
    }

    private void requireOptions(String field, List<Option> options, String tooFew) {
        if (options.size() < 2) {
            add(field, tooFew);
        }
        for (int i = 0; i < options.size(); i++) {
            requireText(field + "[" + i + "].content", options.get(i).content());
        }
    }

    private void requireText(String field, String text) {
        if (text.isBlank()) {
            add(field, CatalogText.REQUIRED_TEXT);
        }
    }

    private void requireUnique(String field, Collection<String> ids) {
        if (new HashSet<>(ids).size() < ids.size()) {
            add(field, "Há itens repetidos.");
        }
    }

    private void wrongFormat() {
        add("type", "A questão e o gabarito não seguem o formato escolhido.");
    }

    private void add(String field, String message) {
        problems.add(new FieldProblem(path + field, message));
    }

    private static List<String> ids(List<Option> options) {
        return options.stream().map(Option::id).toList();
    }

    private static List<String> markers(BlankBody body) {
        return MARKER.matcher(body.template()).results().map((MatchResult marker) -> marker.group(1)).toList();
    }
}
