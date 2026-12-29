package br.com.devquest.identity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class UserRepository {

    private static final String COLUMNS = "SELECT id, name, email, password_hash, status FROM users ";

    private final JdbcClient jdbc;

    UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<User> findByEmail(String email) {
        return jdbc.sql(COLUMNS + "WHERE email = :email").param("email", email).query(User.class).optional();
    }

    Optional<User> findById(UUID id) {
        return jdbc.sql(COLUMNS + "WHERE id = :id").param("id", id).query(User.class).optional();
    }

    /** Cria a conta ainda não confirmada. Vazio se o e-mail já tem dono, mesmo com dois cadastros ao mesmo tempo. */
    Optional<UUID> insertPending(String name, String email, String passwordHash) {
        return jdbc.sql("""
                        INSERT INTO users (name, email, password_hash) VALUES (:name, :email, :hash)
                        ON CONFLICT (email) DO NOTHING RETURNING id""")
                .param("name", name)
                .param("email", email)
                .param("hash", passwordHash)
                .query(UUID.class)
                .optional();
    }

    /** O Google já confirmou o e-mail, por isso a conta nasce ativa e sem senha. */
    Optional<UUID> insertActive(String name, String email) {
        return jdbc.sql("""
                        INSERT INTO users (name, email, status, email_verified_at) VALUES (:name, :email, 'ACTIVE', now())
                        ON CONFLICT (email) DO NOTHING RETURNING id""")
                .param("name", name)
                .param("email", email)
                .query(UUID.class)
                .optional();
    }

    /**
     * Entrega uma conta pendente a quem provou ser dono do e-mail. O cadastro pode ter sido feito por outra
     * pessoa: a senha, o nome e o aceite dos termos escolhidos por ela não valem.
     */
    void claimPending(UUID id, String name) {
        jdbc.sql("""
                        UPDATE users SET status = 'ACTIVE', email_verified_at = now(), password_hash = NULL,
                          name = :name, updated_at = now()
                        WHERE id = :id AND status = 'PENDING_VERIFICATION'""")
                .param("name", name)
                .param("id", id)
                .update();
        jdbc.sql("DELETE FROM user_consents WHERE user_id = :id").param("id", id).update();
    }

    /** Segura a conta até o fim da transação, para dois logins simultâneos não se atropelarem. */
    Optional<User> lockByEmail(String email) {
        return jdbc.sql(COLUMNS + "WHERE email = :email FOR UPDATE").param("email", email)
                .query(User.class).optional();
    }

    Optional<UUID> findIdByGoogle(String subject) {
        return jdbc.sql("SELECT user_id FROM user_identities WHERE provider = 'GOOGLE' AND provider_subject = :subject")
                .param("subject", subject).query(UUID.class).optional();
    }

    boolean hasGoogle(UUID id) {
        return jdbc.sql("SELECT EXISTS (SELECT FROM user_identities WHERE provider = 'GOOGLE' AND user_id = :id)")
                .param("id", id).query(Boolean.class).single();
    }

    /** Falso se a conta já usa outro Google ou se este Google já é de outra conta. */
    boolean linkGoogle(UUID id, String subject) {
        jdbc.sql("""
                        INSERT INTO user_identities (user_id, provider, provider_subject)
                        VALUES (:id, 'GOOGLE', :subject) ON CONFLICT DO NOTHING""")
                .param("id", id)
                .param("subject", subject)
                .update();
        return findIdByGoogle(subject).filter(id::equals).isPresent();
    }

    void rename(UUID id, String name) {
        jdbc.sql("UPDATE users SET name = :name, updated_at = now() WHERE id = :id")
                .param("name", name)
                .param("id", id)
                .update();
    }

    /** Só ativa uma conta pendente: uma conta bloqueada não volta por um link antigo. */
    boolean activate(UUID id) {
        return jdbc.sql("""
                        UPDATE users SET status = 'ACTIVE', email_verified_at = now(), updated_at = now()
                        WHERE id = :id AND status = 'PENDING_VERIFICATION'""")
                .param("id", id)
                .update() == 1;
    }

    void changePassword(UUID id, String passwordHash) {
        jdbc.sql("UPDATE users SET password_hash = :hash, updated_at = now() WHERE id = :id")
                .param("hash", passwordHash)
                .param("id", id)
                .update();
    }

    List<Role> rolesOf(UUID id) {
        return jdbc.sql("SELECT role FROM user_roles WHERE user_id = :id").param("id", id)
                .query((row, index) -> Role.valueOf(row.getString("role")))
                .list().stream().sorted().toList();
    }

    void addRole(UUID id, Role role) {
        jdbc.sql("INSERT INTO user_roles (user_id, role) VALUES (:id, :role) ON CONFLICT DO NOTHING")
                .param("id", id)
                .param("role", role.name())
                .update();
    }

    boolean hasAnyAdmin() {
        return jdbc.sql("SELECT EXISTS (SELECT FROM user_roles WHERE role = 'ADMIN')").query(Boolean.class).single();
    }

    void addConsents(UUID id, Collection<Consent> consents) {
        for (Consent consent : consents) {
            jdbc.sql("""
                            INSERT INTO user_consents (user_id, document, version) VALUES (:id, :document, :version)
                            ON CONFLICT DO NOTHING""")
                    .param("id", id)
                    .param("document", consent.document().name())
                    .param("version", consent.version())
                    .update();
        }
    }

    List<Consent> consentsOf(UUID id) {
        return jdbc.sql("SELECT document, version FROM user_consents WHERE user_id = :id").param("id", id)
                .query(Consent.class).list();
    }
}
