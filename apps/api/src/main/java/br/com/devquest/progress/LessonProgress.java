package br.com.devquest.progress;

/** Quem abriu a lição tem uma destas; quem nunca abriu, nenhuma. */
record LessonProgress(boolean completed, Integer bestScore) {
}
