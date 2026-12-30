package br.com.devquest.content;

import br.com.devquest.identity.PersonalData;
import br.com.devquest.identity.PersonalRows;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** O que alguém da equipe escreveu e revisou. */
@Component
class AuthorData implements PersonalData {

    private final PersonalRows rows;

    AuthorData(PersonalRows rows) {
        this.rows = rows;
    }

    @Override
    public Map<String, Object> export(UUID user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("licoesEscritas", rows.list("""
                SELECT title AS "titulo", version AS "versao", status AS "situacao", created_at AS "criadaEm"
                FROM lesson_versions WHERE author_id = :user ORDER BY created_at""", user));
        data.put("licoesPublicadas", rows.list("""
                SELECT title AS "titulo", version AS "versao", published_at AS "publicadaEm"
                FROM lesson_versions WHERE published_by = :user ORDER BY published_at""", user));
        data.put("revisoesDeLicoes", rows.list("""
                SELECT v.title AS "titulo", v.version AS "versao", r.stage AS "etapa", r.decision AS "decisao",
                  r.comment AS "comentario", r.created_at AS "em"
                FROM content_reviews r JOIN lesson_versions v ON v.id = r.lesson_version_id
                WHERE r.reviewer_id = :user ORDER BY r.created_at""", user));
        return data;
    }

    /** As lições continuam no ar. Quem as escreveu passa a aparecer como conta excluída. */
    @Override
    public void erase(UUID user) {
    }
}
