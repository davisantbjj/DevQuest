package br.com.devquest.identity;

import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Restaurar uma cópia de segurança traz de volta quem excluiu a conta depois dela. {@code restaurar.sh} descobre quem
 * são e sobe a API com {@code ERASE_AGAIN}, para a exclusão ser refeita. Repetir a lista não faz mal.
 */
@Component
class RestoredAccounts implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RestoredAccounts.class);

    private final OwnData ownData;
    private final Sessions sessions;
    private final Set<UUID> ids;

    RestoredAccounts(OwnData ownData, Sessions sessions, @Value("${devquest.erase-again:}") Set<UUID> ids) {
        this.ownData = ownData;
        this.sessions = sessions;
        this.ids = ids;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (UUID id : ids) {
            if (ownData.eraseAgain(id)) {
                sessions.closeAll(id);
                log.info("Exclusão refeita depois da restauração: usuário {}", id);
            }
        }
    }
}
