package br.com.devquest.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LessonOrderTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();
    private static final UUID D = UUID.randomUUID();

    @Test
    void achaCirculoDiretoIndiretoESeparado() {
        assertThat(LessonOrder.hasCycle(Map.of(A, List.of(B), B, List.of(A)))).isTrue();
        assertThat(LessonOrder.hasCycle(Map.of(A, List.of(B), B, List.of(C), C, List.of(A)))).isTrue();
        assertThat(LessonOrder.hasCycle(Map.of(A, List.of(B), C, List.of(D), D, List.of(C)))).isTrue();
    }

    @Test
    void aceitaExigenciasRepetidasEmLosangoENenhuma() {
        assertThat(LessonOrder.hasCycle(Map.of())).isFalse();
        assertThat(LessonOrder.hasCycle(Map.of(B, List.of(A, A)))).isFalse();
        assertThat(LessonOrder.hasCycle(Map.of(B, List.of(A), C, List.of(A), D, List.of(B, C)))).isFalse();
    }
}
