package br.com.devquest.administration;

import br.com.devquest.content.Catalog.PageInfo;
import br.com.devquest.identity.AccountStatus;
import br.com.devquest.identity.Role;
import br.com.devquest.shared.SearchText;
import br.com.devquest.shared.error.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta das contas no painel. Quem as muda é UserAdministration. */
@Service
class UserDirectory {

    private static final String COLUMNS = """
            SELECT u.id, u.name, u.email, u.status, u.created_at,
              ARRAY(SELECT role FROM user_roles WHERE user_id = u.id) AS roles
            """;
    /** Uma conta excluída não tem mais nada para mostrar nem mudar. */
    private static final String EXISTING = "FROM users u WHERE u.status <> 'DELETED' ";
    private static final String SEARCH = "AND " + SearchText.plain("u.name || ' ' || u.email") + " LIKE :q ";

    private final JdbcClient jdbc;

    UserDirectory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record AdminUser(UUID id, String name, String email, AccountStatus status, List<Role> roles, Instant createdAt) {
    }

    record AdminUserPage(List<AdminUser> items, PageInfo page) {
    }

    /** Em ordem alfabética, com a equipe antes dos alunos. */
    @Transactional(readOnly = true)
    public AdminUserPage find(String q, int page, int size) {
        String where = EXISTING + (q == null || q.isBlank() ? "" : SEARCH);
        String pattern = q == null ? "" : SearchText.pattern(q);
        long total = jdbc.sql("SELECT count(*) " + where).param("q", pattern).query(Long.class).single();
        List<AdminUser> items = jdbc.sql(COLUMNS + where + """
                        ORDER BY EXISTS (SELECT FROM user_roles WHERE user_id = u.id AND role <> 'STUDENT') DESC,
                          lower(u.name), u.id
                        LIMIT :size OFFSET :offset""")
                .param("q", pattern)
                .param("size", size)
                .param("offset", (long) page * size)
                .query(UserDirectory::user).list();
        return new AdminUserPage(items, new PageInfo(page, size, total, (total + size - 1) / size));
    }

    AdminUser get(UUID id) {
        return jdbc.sql(COLUMNS + EXISTING + "AND u.id = :id").param("id", id)
                .query(UserDirectory::user).optional().orElseThrow(ApiException::notFound);
    }

    private static AdminUser user(ResultSet row, int number) throws SQLException {
        String[] roles = (String[]) row.getArray("roles").getArray();
        return new AdminUser(row.getObject("id", UUID.class), row.getString("name"), row.getString("email"),
                AccountStatus.valueOf(row.getString("status")), Arrays.stream(roles).map(Role::valueOf).sorted().toList(),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
