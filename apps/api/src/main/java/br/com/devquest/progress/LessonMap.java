package br.com.devquest.progress;

import br.com.devquest.content.Catalog.LessonNode;
import br.com.devquest.content.Catalog.LessonState;
import br.com.devquest.content.Catalog.PathLesson;
import br.com.devquest.content.Catalog.Prerequisite;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A regra que libera as lições de uma trilha. Não usa banco. */
final class LessonMap {

    private LessonMap() {
    }

    /**
     * Uma lição abre quando a anterior e os pré-requisitos extras estão concluídos. Quem já a abriu não a perde, mesmo
     * que o editor ponha outra no meio do caminho.
     *
     * @param lessons as lições de uma só trilha, em ordem
     */
    static List<LessonNode> of(List<PathLesson> lessons, Map<UUID, LessonProgress> progress) {
        List<LessonNode> nodes = new ArrayList<>();
        boolean previousDone = true;
        for (PathLesson lesson : lessons) {
            LessonProgress own = progress.get(lesson.id());
            List<Prerequisite> missing = lesson.prerequisites().stream()
                    .filter(needed -> !completed(progress.get(needed.id())))
                    .map(needed -> new Prerequisite(needed.id(), needed.title(), false))
                    .toList();
            LessonState state;
            if (own != null) {
                state = own.completed() ? LessonState.COMPLETED : LessonState.IN_PROGRESS;
            } else {
                state = previousDone && missing.isEmpty() ? LessonState.AVAILABLE : LessonState.LOCKED;
            }
            nodes.add(new LessonNode(lesson.id(), lesson.title(), lesson.estimatedMinutes(), state,
                    own == null ? null : own.bestScore(), state == LessonState.LOCKED ? missing : List.of()));
            previousDone = state == LessonState.COMPLETED;
        }
        return nodes;
    }

    /**
     * A primeira que dá para estudar agora. Se todas as que faltam estiverem bloqueadas, a primeira delas, que diz o
     * que ela exige. Null se não falta nenhuma.
     */
    static LessonNode next(List<LessonNode> lessons) {
        List<LessonNode> pending = lessons.stream().filter(node -> node.state() != LessonState.COMPLETED).toList();
        return pending.stream().filter(node -> node.state() != LessonState.LOCKED).findFirst()
                .orElse(pending.isEmpty() ? null : pending.getFirst());
    }

    private static boolean completed(LessonProgress progress) {
        return progress != null && progress.completed();
    }
}
