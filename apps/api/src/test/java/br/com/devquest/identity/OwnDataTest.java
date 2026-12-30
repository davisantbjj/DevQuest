package br.com.devquest.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.MailInbox;
import br.com.devquest.PlacementFlow;
import br.com.devquest.StudyFlow;
import br.com.devquest.content.LessonFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Baixar os dados e excluir a conta. */
@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class, StudyFlow.class, PlacementFlow.class})
class OwnDataTest {

    /** Somem com a conta. */
    private static final List<String> ERASED = List.of("daily_activity.user_id", "review_items.user_id",
            "student_journeys.user_id", "student_profiles.user_id", "student_stats.user_id",
            "user_achievements.user_id", "user_consents.user_id", "user_identities.user_id", "user_missions.user_id",
            "user_roles.user_id", "user_tokens.user_id", "xp_transactions.user_id");

    /** Ficam, sem nada que diga quem era a pessoa. */
    private static final List<String> KEPT = List.of("audit_logs.actor_user_id", "content_reviews.reviewer_id",
            "lesson_progress.user_id", "lesson_sessions.user_id", "lesson_versions.author_id",
            "lesson_versions.published_by", "level_assessments.user_id", "path_enrollments.user_id",
            "placement_tests.user_id", "review_attempts.user_id");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    @Autowired
    private StudyFlow study;

    @Autowired
    private PlacementFlow placement;

    @Autowired
    private MailInbox inbox;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private OwnData ownData;

    @Autowired
    private Sessions sessions;

    /** Uma tabela nova ligada à pessoa quebra este teste até alguém decidir o que acontece com ela. */
    @Test
    void todaTabelaLigadaAPessoaTemDestinoNaExclusao() {
        List<String> columns = jdbc.sql("""
                        SELECT c.conrelid::regclass || '.' || a.attname FROM pg_constraint c
                          JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = c.conkey[1]
                        WHERE c.contype = 'f' AND c.confrelid = 'users'::regclass""")
                .query(String.class).list();
        assertThat(columns).containsExactlyInAnyOrderElementsOf(
                Stream.concat(ERASED.stream(), KEPT.stream()).toList());
    }

    @Test
    void baixaTudoOQueEDaPessoaEAExclusaoApagaOQueAIdentifica() throws Exception {
        String mark = "Marca" + UUID.randomUUID().toString().replace("-", "");
        String email = accounts.registerActive();
        Cookie student = accounts.session(email);
        String id = JsonPath.read(LessonFlow.body(accounts.me(student)), "$.id");
        studyEverything(student, mark);
        jdbc.sql("""
                INSERT INTO audit_logs (action, target_type, target_id, metadata)
                VALUES ('USER_BLOCKED', 'USER', ?::uuid, jsonb_build_object('reason', ?))""").params(id, mark).update();

        String exported = LessonFlow.body(export(student).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("devquest-meus-dados.json")))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.conta.email").value(email))
                .andExpect(jsonPath("$.conta.papeis[0]").value("STUDENT"))
                .andExpect(jsonPath("$.perfil.curso").value(mark))
                .andExpect(jsonPath("$.aceites.length()").value(2))
                .andExpect(jsonPath("$.trilhas[0].titulo").value("Trilha"))
                .andExpect(jsonPath("$.licoes[*].titulo", hasItem("Lacunas")))
                .andExpect(jsonPath("$.passagensPorLicoes[0].respostas[0].resposta.1").value(mark))
                .andExpect(jsonPath("$.passagensPorLicoes[0].respostas[1].resposta[0]").value("Um"))
                .andExpect(jsonPath("$.revisoesMarcadas.length()").value(1))
                .andExpect(jsonPath("$.nivelamentos[0].respostas[0].certa").isEmpty())
                .andExpect(jsonPath("$.testesDeModulo[0].respostas.length()").value(1))
                .andExpect(jsonPath("$.pontos.ultimaSequencia").value(1))
                .andExpect(jsonPath("$.conquistas[0].titulo").value("Primeiro commit"))
                .andExpect(jsonPath("$.registrosDeAuditoria[0].feitaPorVoce").value(false)));
        assertThat(exported).doesNotContain("argon2", "correctOptionIds", "Porque sim", "accepted");

        for (String column : ERASED) {
            if (!column.startsWith("user_identities") && !column.startsWith("student_journeys")) {
                assertThat(rows(column, id)).as(column).isPositive();
            }
        }
        accounts.send(HttpMethod.DELETE, "/api/v1/me", confirmation(AccountFlow.PASSWORD), student)
                .andExpect(status().isNoContent()).andExpect(cookie().maxAge("SESSION", 0));

        for (String column : ERASED) {
            assertThat(rows(column, id)).as(column).isZero();
        }
        assertThat(rows("lesson_sessions.user_id", id)).isPositive();
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM question_attempts a JOIN lesson_sessions s ON s.id = a.session_id
                        WHERE s.user_id = ?::uuid AND a.answer = '{}'""").param(id).query(Integer.class).single())
                .isEqualTo(2);
        List<String> tables = jdbc.sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public'")
                .query(String.class).list();
        for (String table : tables) {
            for (String personal : List.of(mark, email)) {
                assertThat(jdbc.sql("SELECT count(*) FROM " + table + " t WHERE t::text LIKE '%' || ? || '%'")
                        .param(personal).query(Integer.class).single()).as(table).isZero();
            }
        }
        assertThat(jdbc.sql("SELECT action FROM audit_logs WHERE target_id = ?::uuid ORDER BY created_at").param(id)
                .query(String.class).list()).containsExactly("USER_BLOCKED", "USER_DELETED");
        assertThat(inbox.to(email, 2).getLast().getSubject()).contains("excluída");
    }

    /** Uma cópia de segurança restaurada traz a conta de volta; a API refaz a exclusão ao subir. */
    @Test
    void refazAExclusaoDepoisDeUmaRestauracao() throws Exception {
        String email = accounts.registerActive();
        Cookie session = accounts.session(email);
        UUID id = UUID.fromString(JsonPath.read(LessonFlow.body(accounts.me(session)), "$.id"));
        var restored = new RestoredAccounts(ownData, sessions, Set.of(id, UUID.randomUUID()));

        restored.run(null);
        restored.run(null);

        accounts.me(session).andExpect(status().isUnauthorized());
        assertThat(jdbc.sql("SELECT status FROM users WHERE id = ? AND email IS NULL").param(id)
                .query(String.class).single()).isEqualTo("DELETED");
        assertThat(jdbc.sql("SELECT action FROM audit_logs WHERE target_id = ?").param(id)
                .query(String.class).list()).containsExactly("USER_DELETED");
    }

    @Test
    void depoisDeExcluirNinguemEntraEOEmailPodeCriarOutraConta() throws Exception {
        String email = accounts.registerActive();
        Cookie phone = accounts.session(email);
        Cookie laptop = accounts.session(email);
        String id = JsonPath.read(LessonFlow.body(accounts.me(phone)), "$.id");
        accounts.send(HttpMethod.DELETE, "/api/v1/me", confirmation(AccountFlow.PASSWORD), phone)
                .andExpect(status().isNoContent());

        accounts.me(phone).andExpect(status().isUnauthorized());
        accounts.me(laptop).andExpect(status().isUnauthorized());
        accounts.login(email, AccountFlow.PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
        accounts.register(email).andExpect(status().isAccepted());
        assertThat(jdbc.sql("SELECT id::text FROM users WHERE email = ?").param(email).query(String.class).single())
                .isNotEqualTo(id);
    }

    @ParameterizedTest
    @ValueSource(strings = {"excluir", "", "EXCLUIR "})
    void semAPalavraExataNaoExclui(String word) throws Exception {
        Cookie student = accounts.session(accounts.registerActive());
        accounts.send(HttpMethod.DELETE, "/api/v1/me",
                        Map.of("confirmation", word, "password", AccountFlow.PASSWORD), student)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("confirmation"));
        accounts.me(student).andExpect(status().isOk());
    }

    @Test
    void pedeASenhaELimitaAsTentativas() throws Exception {
        Cookie student = accounts.session(accounts.registerActive());
        accounts.send(HttpMethod.DELETE, "/api/v1/me", Map.of("confirmation", "EXCLUIR"), student)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("password"));
        for (int i = 0; i < 5; i++) {
            accounts.send(HttpMethod.DELETE, "/api/v1/me", confirmation("senha errada mesmo"), student)
                    .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));
        }
        accounts.send(HttpMethod.DELETE, "/api/v1/me", confirmation(AccountFlow.PASSWORD), student)
                .andExpect(status().isTooManyRequests());
        accounts.me(student).andExpect(status().isOk());
    }

    @Test
    void contaQueSoUsaOGoogleExcluiSemSenha() throws Exception {
        String email = accounts.registerActive();
        Cookie student = accounts.session(email);
        String subject = UUID.randomUUID().toString();
        jdbc.sql("""
                INSERT INTO user_identities (user_id, provider, provider_subject)
                SELECT id, 'GOOGLE', ? FROM users WHERE email = ?""").params(subject, email).update();
        jdbc.sql("UPDATE users SET password_hash = NULL WHERE email = ?").param(email).update();

        accounts.send(HttpMethod.DELETE, "/api/v1/me", Map.of("confirmation", "EXCLUIR"), student)
                .andExpect(status().isNoContent());
        assertThat(jdbc.sql("SELECT count(*) FROM user_identities WHERE provider_subject = ?").param(subject)
                .query(Integer.class).single()).isZero();
    }

    @Test
    void licaoDeQuemSaiuContinuaNoArSemONome() throws Exception {
        String email = accounts.registerActive();
        jdbc.sql("INSERT INTO user_roles (user_id, role) SELECT id, 'ADMIN' FROM users WHERE email = ?").param(email)
                .update();
        accounts.staffSession("ADMIN");
        Cookie author = accounts.session(email);
        StudyFlow.Path path = study.path(author, List.of(), "Variáveis");
        String version = jdbc.sql("SELECT id::text FROM lesson_versions WHERE lesson_id = ?::uuid")
                .param(path.lessons().getFirst()).query(String.class).single();
        export(author).andExpect(jsonPath("$.licoesEscritas[0].titulo").value("Variáveis"));

        accounts.send(HttpMethod.DELETE, "/api/v1/me", confirmation(AccountFlow.PASSWORD), author)
                .andExpect(status().isNoContent());

        study.read("/learning-paths/" + path.slug()).andExpect(status().isOk());
        study.read("/admin/lesson-versions/" + version, accounts.staffSession("CONTENT_EDITOR"))
                .andExpect(jsonPath("$.authorName").value("Conta excluída"));
    }

    /** Perfil, lição com um erro, teste de módulo e nivelamento abertos. */
    private void studyEverything(Cookie student, String mark) throws Exception {
        accounts.send(HttpMethod.PUT, "/api/v1/me/profile", Map.of("universityCourse", mark, "startingPoint",
                "CHOOSE_PATHS", "experienceLevel", "BASIC", "goals", List.of("faculdade"), "priorKnowledge", List.of(),
                "timezone", "America/Sao_Paulo", "dailyGoalMinutes", 20), student).andExpect(status().isOk());
        Cookie admin = accounts.staffSession("ADMIN");
        Map<String, Object> blank = Map.of("type", "FILL_BLANK", "prompt", "Complete.",
                "body", Map.of("language", "java", "template", "int {{1}};", "blanks", List.of(Map.of("id", "1"))),
                "answerKey", Map.of("blanks", Map.of("1", Map.of("accepted", List.of("x"), "caseSensitive", true))),
                "explanation", "Porque sim.", "skillIds", List.of());
        StudyFlow.Path path = study.path(admin, List.of(blank, PlacementFlow.choice(List.of())), "Lacunas");
        study.enroll(path.id(), student);
        String opened = LessonFlow.body(study.open(path.lessons().getFirst(), student));
        String session = JsonPath.read(opened, "$.id");
        String first = JsonPath.read(opened, "$.questions[0].id");
        study.answer(session, first, Map.of("blanks", Map.of("1", mark)), student).andExpect(status().isOk());
        study.answer(session, JsonPath.read(opened, "$.questions[1].id"), PlacementFlow.RIGHT, student)
                .andExpect(status().isOk());

        PlacementFlow.Path other = placement.path(admin, 2, 1);
        study.enroll(other.id(), student);
        StudyFlow.Path reading = study.path(admin, List.of(), "Leitura");
        study.enroll(reading.id(), student);
        study.study(reading.lessons().getFirst(), student);
        study.send(HttpMethod.POST, "/modules/" + other.modules().getFirst() + "/placement-tests", Map.of(), student)
                .andExpect(status().is2xxSuccessful());
        study.send(HttpMethod.POST, "/me/level-assessments", Map.of("paths",
                List.of(Map.of("pathId", other.id(), "hasExperience", true))), student)
                .andExpect(status().is2xxSuccessful());
    }

    private int rows(String column, String user) {
        String[] parts = column.split("\\.");
        return jdbc.sql("SELECT count(*) FROM " + parts[0] + " WHERE " + parts[1] + " = ?::uuid").param(user)
                .query(Integer.class).single();
    }

    private ResultActions export(Cookie user) throws Exception {
        return mvc.perform(get("/api/v1/me/export").cookie(user));
    }

    private static Map<String, String> confirmation(String password) {
        return Map.of("confirmation", "EXCLUIR", "password", password);
    }
}
