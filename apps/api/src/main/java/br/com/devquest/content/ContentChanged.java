package br.com.devquest.content;

import java.util.Map;
import java.util.UUID;

/**
 * Alguém da equipe mudou o conteúdo. É publicado dentro da transação da mudança, e a auditoria o grava nela:
 * ou ficam as duas coisas, ou nenhuma.
 */
public record ContentChanged(UUID actorId, String action, String targetType, UUID targetId,
        Map<String, Object> metadata) {
}
