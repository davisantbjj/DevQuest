package br.com.devquest.progress;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.devquest.content.Catalog.LessonNode;
import br.com.devquest.content.Catalog.LessonState;
import br.com.devquest.content.Catalog.Needed;
import br.com.devquest.content.Catalog.PathLesson;
import br.com.devquest.content.Catalog.Prerequisite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LessonMapTest {

    private static final LessonProgress DONE = new LessonProgress(LessonState.COMPLETED, 80);
    private static final LessonProgress OPEN = new LessonProgress(LessonState.IN_PROGRESS, null);
    private static final LessonProgress SKIPPED = new LessonProgress(LessonState.SKIPPED, null);

    private final Needed other = new Needed(UUID.randomUUID(), "De outra trilha");
    private final PathLesson a = lesson("A");
    private final PathLesson b = lesson("B");
    private final PathLesson c = lesson("C", other);
    private final PathLesson d = lesson("D");
    private final List<PathLesson> path = List.of(a, b, c, d);

    @Test
    void cadaLicaoAbreDepoisDaAnterior() {
        assertThat(states(Map.of())).containsExactly(
                LessonState.AVAILABLE, LessonState.LOCKED, LessonState.LOCKED, LessonState.LOCKED);
        assertThat(states(Map.of(a.id(), OPEN))).startsWith(LessonState.IN_PROGRESS, LessonState.LOCKED);
        assertThat(states(Map.of(a.id(), DONE))).startsWith(LessonState.COMPLETED, LessonState.AVAILABLE);
    }

    @Test
    void preRequisitoExtraTambemSeguraALicaoEDizQualFalta() {
        Map<UUID, LessonProgress> progress = Map.of(a.id(), DONE, b.id(), DONE, other.id(), OPEN);
        LessonNode blocked = LessonMap.of(path, progress).get(2);

        assertThat(blocked.state()).isEqualTo(LessonState.LOCKED);
        assertThat(blocked.missingPrerequisites())
                .containsExactly(new Prerequisite(other.id(), other.title(), false));
        assertThat(LessonMap.next(LessonMap.of(path, progress))).isEqualTo(blocked);
        assertThat(states(Map.of(a.id(), DONE, b.id(), DONE, other.id(), DONE)).get(2))
                .isEqualTo(LessonState.AVAILABLE);
    }

    @Test
    void quemJaAbriuNaoPerdeALicaoQuandoEntraOutraAntesDela() {
        Map<UUID, LessonProgress> progress = Map.of(a.id(), DONE, c.id(), DONE, d.id(), OPEN);

        assertThat(states(progress)).containsExactly(
                LessonState.COMPLETED, LessonState.AVAILABLE, LessonState.COMPLETED, LessonState.IN_PROGRESS);
        assertThat(LessonMap.next(LessonMap.of(path, progress)).title()).isEqualTo("B");
    }

    @Test
    void aDispensadaLiberaAsSeguintesENaoFicaPendente() {
        Map<UUID, LessonProgress> progress = Map.of(a.id(), SKIPPED, b.id(), SKIPPED, other.id(), SKIPPED);

        assertThat(states(progress)).containsExactly(
                LessonState.SKIPPED, LessonState.SKIPPED, LessonState.AVAILABLE, LessonState.LOCKED);
        assertThat(LessonMap.next(LessonMap.of(path, progress)).title()).isEqualTo("C");
        assertThat(LessonMap.next(LessonMap.of(List.of(a), progress))).isNull();
    }

    @Test
    void semNadaPendenteNaoHaProxima() {
        assertThat(LessonMap.next(LessonMap.of(List.of(a), Map.of(a.id(), DONE)))).isNull();
        assertThat(LessonMap.next(List.of())).isNull();
    }

    private List<LessonState> states(Map<UUID, LessonProgress> progress) {
        return LessonMap.of(path, progress).stream().map(LessonNode::state).toList();
    }

    private static PathLesson lesson(String title, Needed... prerequisites) {
        return new PathLesson(null, null, UUID.randomUUID(), title, 5, List.of(prerequisites));
    }
}
