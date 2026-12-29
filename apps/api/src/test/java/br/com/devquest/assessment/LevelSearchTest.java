package br.com.devquest.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.devquest.assessment.LevelSearch.Candidate;
import br.com.devquest.assessment.LevelSearch.Given;
import br.com.devquest.content.Level;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class LevelSearchTest {

    @Test
    void achaONivelDeQuemDominaAteCertoModuloSemPassarDoMaximo() {
        for (int size = 1; size <= 9; size++) {
            List<Candidate> modules = modules(size, 5);
            for (int known = 0; known <= size; known++) {
                List<Given> answers = new ArrayList<>();
                Optional<UUID> next;
                while ((next = LevelSearch.next(modules, answers)).isPresent()) {
                    UUID module = next.get();
                    answers.add(new Given(module, ids(modules).indexOf(module) < known));
                }
                assertThat(LevelSearch.mastered(modules, answers)).isEqualTo(known);
                assertThat(answers).hasSizeLessThanOrEqualTo(LevelSearch.maxQuestions(modules));
            }
        }
    }

    @Test
    void comecaNoMeioSobeComDoisAcertosEDesceNoPrimeiroErro() {
        List<Candidate> modules = modules(5, 5);
        List<UUID> ids = ids(modules);
        assertThat(LevelSearch.next(modules, List.of())).contains(ids.get(2));
        Given right = new Given(ids.get(2), true);
        assertThat(LevelSearch.next(modules, List.of(right))).contains(ids.get(2));
        assertThat(LevelSearch.next(modules, List.of(right, right))).contains(ids.get(3));
        assertThat(LevelSearch.next(modules, List.of(right, new Given(ids.get(2), false)))).contains(ids.get(0));
    }

    @Test
    void asTrilhasPropostasDaoNoMaximoVinteEOitoPerguntas() {
        assertThat(IntStream.of(6, 5, 3, 5, 6).map(size -> LevelSearch.maxQuestions(modules(size, 5))).sum())
                .isEqualTo(28);
    }

    @Test
    void moduloSemQuestoesNaoETestadoEComUmaSoBastaUmAcerto() {
        Candidate reading = new Candidate(UUID.randomUUID(), 0);
        Candidate single = new Candidate(UUID.randomUUID(), 1);
        List<Candidate> modules = List.of(reading, single, new Candidate(UUID.randomUUID(), 0));

        assertThat(LevelSearch.next(modules, List.of())).contains(single.id());
        List<Given> right = List.of(new Given(single.id(), true));
        assertThat(LevelSearch.next(modules, right)).isEmpty();
        assertThat(LevelSearch.mastered(modules, right)).isEqualTo(2);
        assertThat(LevelSearch.next(List.of(reading), List.of())).isEmpty();
        assertThat(LevelSearch.maxQuestions(List.of(reading))).isZero();
    }

    @Test
    void aReguaDoNivel() {
        assertThat(LevelSearch.level(0, 0)).isEqualTo(Level.BEGINNER);
        assertThat(LevelSearch.level(0, 5)).isEqualTo(Level.BEGINNER);
        assertThat(LevelSearch.level(1, 6)).isEqualTo(Level.BASIC);
        assertThat(LevelSearch.level(3, 6)).isEqualTo(Level.BASIC);
        assertThat(LevelSearch.level(3, 5)).isEqualTo(Level.INTERMEDIATE);
        assertThat(LevelSearch.level(5, 5)).isEqualTo(Level.ADVANCED);
    }

    private static List<Candidate> modules(int size, int questions) {
        return IntStream.range(0, size).mapToObj(i -> new Candidate(UUID.randomUUID(), questions)).toList();
    }

    private static List<UUID> ids(List<Candidate> modules) {
        return modules.stream().map(Candidate::id).toList();
    }
}
