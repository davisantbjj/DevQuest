package br.com.devquest.identity;

/** Estados da conta (docs/uml/antes-mvp/20-estados-conta.svg). */
public enum AccountStatus {
    PENDING_VERIFICATION,
    ACTIVE,
    BLOCKED,
    DELETED
}
