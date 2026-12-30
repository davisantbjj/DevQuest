package br.com.devquest.identity;

import java.util.Map;
import java.util.UUID;

/**
 * Um papel mudou, ou a conta foi bloqueada, desbloqueada ou excluída. É publicado dentro da transação da mudança,
 * e a auditoria o grava nela. Os detalhes não levam nome nem e-mail.
 */
public record AccountChanged(UUID actorId, String action, UUID userId, Map<String, Object> metadata) {
}
