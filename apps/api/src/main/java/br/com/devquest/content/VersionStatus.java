package br.com.devquest.content;

/** Situação de uma versão de lição. Só o rascunho pode ser editado, e o banco garante isso. */
enum VersionStatus {
    DRAFT,
    TECHNICAL_REVIEW,
    PEDAGOGICAL_REVIEW,
    APPROVED,
    PUBLISHED,
    ARCHIVED
}
