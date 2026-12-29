package br.com.devquest.progress;

import br.com.devquest.content.Catalog.LessonState;

/** Quem abriu a lição, ou foi dispensado dela, tem uma destas. */
record LessonProgress(LessonState state, Integer bestScore) {
}
