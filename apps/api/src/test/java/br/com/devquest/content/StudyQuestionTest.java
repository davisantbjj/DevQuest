package br.com.devquest.content;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.devquest.content.Question.ChoiceBody;
import br.com.devquest.content.Question.ChoiceKey;
import br.com.devquest.content.Question.Option;
import br.com.devquest.content.Question.OrderBody;
import br.com.devquest.content.Question.OrderKey;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class StudyQuestionTest {

    private static final List<Option> OPTIONS = Stream.of("a", "b", "c").map(id -> new Option(id, id)).toList();

    @Test
    void blocosNuncaChegamEmUmaOrdemAceita() {
        List<String> right = List.of("a", "b", "c");
        List<String> alsoRight = List.of("b", "a", "c");
        StudyQuestion question = question(Question.Type.ORDER_BLOCKS, new OrderBody(OPTIONS, "java"),
                new OrderKey(List.of(right, alsoRight)));

        Set<List<String>> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            seen.add(((OrderBody) question.body(UUID.randomUUID())).blocks().stream().map(Option::id).toList());
        }
        assertThat(seen).hasSizeGreaterThan(1).doesNotContain(right, alsoRight);
    }

    @Test
    void aMesmaSementeDaAMesmaOrdemSemDependerDaOrdemDoBanco() {
        UUID id = UUID.randomUUID();
        UUID seed = UUID.randomUUID();
        ChoiceKey key = new ChoiceKey(List.of("a"), Map.of());
        StudyQuestion stored = new StudyQuestion(id, 1, of(Question.Type.SINGLE_CHOICE, new ChoiceBody(OPTIONS), key));
        StudyQuestion reversed = new StudyQuestion(id, 1,
                of(Question.Type.SINGLE_CHOICE, new ChoiceBody(OPTIONS.reversed()), key));

        assertThat(stored.body(seed)).isEqualTo(stored.body(seed)).isEqualTo(reversed.body(seed));
        assertThat(((ChoiceBody) stored.body(seed)).options()).containsExactlyInAnyOrderElementsOf(OPTIONS);
    }

    private static StudyQuestion question(Question.Type type, Question.Body body, Question.Key key) {
        return new StudyQuestion(UUID.randomUUID(), 1, of(type, body, key));
    }

    private static Question of(Question.Type type, Question.Body body, Question.Key key) {
        return new Question(UUID.randomUUID(), type, "Qual?", body, key, null, "Porque sim.", List.of());
    }
}
