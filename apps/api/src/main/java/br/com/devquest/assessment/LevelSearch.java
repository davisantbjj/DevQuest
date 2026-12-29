package br.com.devquest.assessment;

import br.com.devquest.content.Level;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Acha até onde o aluno domina uma trilha, como em uma busca binária: começa por um módulo do meio, sobe se ele acertar
 * e desce no primeiro erro. Não usa banco: tudo sai das respostas já dadas, então dá para parar e retomar.
 */
final class LevelSearch {

    /** Acertos para considerar um módulo dominado. */
    private static final int QUESTIONS_PER_MODULE = 2;

    private LevelSearch() {
    }

    /** @param questions quantas o módulo tem; sem nenhuma, ele não pode ser testado */
    record Candidate(UUID id, int questions) {
    }

    record Given(UUID module, boolean correct) {
    }

    /** O módulo da próxima pergunta, ou vazio se o nível já está claro. */
    static Optional<UUID> next(List<Candidate> modules, List<Given> answers) {
        int from = mastered(modules, answers);
        int to = IntStream.range(from, modules.size()).filter(i -> missed(modules.get(i), answers)).findFirst()
                .orElse(modules.size());
        List<Candidate> open = modules.subList(from, to).stream().filter(module -> module.questions() > 0).toList();
        if (open.isEmpty()) {
            return Optional.empty();
        }
        return open.stream().filter(module -> correct(module, answers) > 0).findFirst()
                .or(() -> Optional.of(open.get((open.size() - 1) / 2)))
                .map(Candidate::id);
    }

    /** Quantos módulos, desde o primeiro, o aluno domina: quem domina um módulo domina os anteriores. */
    static int mastered(List<Candidate> modules, List<Given> answers) {
        return IntStream.range(0, modules.size())
                .filter(i -> !missed(modules.get(i), answers)
                        && correct(modules.get(i), answers) >= Math.clamp(modules.get(i).questions(), 1,
                                QUESTIONS_PER_MODULE))
                .map(i -> i + 1).max().orElse(0);
    }

    /** O máximo de perguntas que uma trilha pode ter. */
    static int maxQuestions(List<Candidate> modules) {
        int testable = (int) modules.stream().filter(module -> module.questions() > 0).count();
        int rounds = Integer.SIZE - Integer.numberOfLeadingZeros(testable);
        return rounds * QUESTIONS_PER_MODULE;
    }

    static Level level(int mastered, int total) {
        if (mastered == 0) {
            return Level.BEGINNER;
        }
        if (mastered == total) {
            return Level.ADVANCED;
        }
        return mastered * 2 <= total ? Level.BASIC : Level.INTERMEDIATE;
    }

    private static boolean missed(Candidate module, List<Given> answers) {
        return answers.stream().anyMatch(answer -> answer.module().equals(module.id()) && !answer.correct());
    }

    private static long correct(Candidate module, List<Given> answers) {
        return answers.stream().filter(answer -> answer.module().equals(module.id()) && answer.correct()).count();
    }
}
