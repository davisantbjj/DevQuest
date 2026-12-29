package br.com.devquest.content;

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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Uma questão que o aluno responde. O gabarito fica aqui dentro: quem usa esta classe pede o que o aluno já pode ver.
 */
public final class StudyQuestion {

    private final UUID id;
    private final int position;
    private final Question question;

    StudyQuestion(UUID id, int position, Question question) {
        this.id = id;
        this.position = position;
        this.question = question;
    }

    Question question() {
        return question;
    }

    public UUID id() {
        return id;
    }

    /** Igual em todas as versões da questão. */
    public UUID key() {
        return question.questionKey();
    }

    public int position() {
        return position;
    }

    public Question.Type type() {
        return question.type();
    }

    public String prompt() {
        return question.prompt();
    }

    public boolean hasHint() {
        return question.hint() != null;
    }

    /**
     * O que o aluno vê para responder, com alternativas e blocos embaralhados. A mesma semente dá sempre a mesma
     * ordem, para nada trocar de lugar quando a página recarrega.
     */
    public Question.Body body(UUID seed) {
        Random random = new Random(seed.getMostSignificantBits() ^ id.getLeastSignificantBits());
        return switch (question.body()) {
            case ChoiceBody body -> new ChoiceBody(shuffle(body.options(), random));
            case OrderBody body when question.answerKey() instanceof OrderKey key ->
                    new OrderBody(unsolved(body, key, shuffle(body.blocks(), random)), body.language());
            case Question.Body body -> body;
        };
    }

    /** Lança ANSWER_SHAPE_INVALID se a resposta não tiver o formato da questão. */
    public boolean accepts(Answer answer) {
        return Grader.grade(question, answer).correct();
    }

    /** O comentário do editor sobre o que foi marcado, ou null. */
    public String feedback(Answer answer) {
        return Grader.grade(question, answer).feedback();
    }

    /** Só depois do primeiro erro. */
    public String hint() {
        return question.hint();
    }

    /** Só depois de acertar ou do terceiro erro. */
    public String explanation() {
        return question.explanation();
    }

    /** Uma resposta certa. Só depois de acertar ou do terceiro erro. */
    public Answer solution() {
        return switch (question.answerKey()) {
            case ChoiceKey key -> new ChoiceAnswer(key.correctOptionIds());
            case BlankKey key -> new BlankAnswer(key.blanks().entrySet().stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, blank -> blank.getValue().accepted().getFirst())));
            case OrderKey key -> new OrderAnswer(key.acceptedOrders().getFirst());
        };
    }

    /**
     * Parte da ordem dos códigos, e não da ordem do banco: os blocos são guardados na ordem certa, e quem conhecesse
     * a semente poderia desfazer o embaralhamento.
     */
    private static List<Option> shuffle(List<Option> options, Random random) {
        List<Option> shuffled = new ArrayList<>(options);
        shuffled.sort(Comparator.comparing(Option::id));
        Collections.shuffle(shuffled, random);
        return shuffled;
    }

    /** Se o acaso já deu uma ordem aceita, gira os blocos até deixar de ser. Blocos todos iguais não têm saída. */
    private static List<Option> unsolved(OrderBody body, OrderKey key, List<Option> blocks) {
        for (int turn = 0; turn < blocks.size() && Grader.order(body, key, blocks.stream().map(Option::id).toList());
                turn++) {
            Collections.rotate(blocks, 1);
        }
        return blocks;
    }
}
