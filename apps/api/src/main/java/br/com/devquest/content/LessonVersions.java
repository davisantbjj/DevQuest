package br.com.devquest.content;

import br.com.devquest.content.LessonIndex.AdminLesson;
import br.com.devquest.shared.error.ApiException;
import br.com.devquest.shared.error.FieldProblem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * O conteúdo da lição e o caminho dele até o ar: rascunho, revisão técnica, revisão pedagógica, aprovada, publicada
 * e arquivada. Tudo o que muda a situação segura a trilha até o fim da transação; salvar usa a trava otimista.
 */
@Service
class LessonVersions {

    private static final TypeReference<List<ContentBlock>> BLOCKS = new TypeReference<>() {
    };
    private static final TypeReference<List<Reference>> REFERENCES = new TypeReference<>() {
    };

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Paths paths;
    private final LessonIndex index;
    private final LessonOrder order;
    private final Assets assets;
    private final Questions questions;
    private final ContentProperties properties;
    private final ApplicationEventPublisher events;

    LessonVersions(JdbcClient jdbc, JsonMapper json, Paths paths, LessonIndex index, LessonOrder order, Assets assets,
            Questions questions, ContentProperties properties, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.json = json;
        this.paths = paths;
        this.index = index;
        this.order = order;
        this.assets = assets;
        this.questions = questions;
        this.properties = properties;
        this.events = events;
    }

    record Reference(
            @NotNull(message = CatalogText.REQUIRED_TEXT)
            @Size(max = 200, message = "Use até 200 letras.")
            String title,

            @NotNull(message = CatalogText.REQUIRED_TEXT)
            @Pattern(regexp = "|(?i)https?://\\S+", message = "Comece com https:// e não use espaços.")
            @Size(max = 2000, message = "O endereço é longo demais.")
            String url) {

        Reference {
            title = CatalogText.strip(title);
            url = CatalogText.strip(url);
        }
    }

    record VersionInput(
            @NotNull(message = CatalogText.REQUIRED_TEXT) Integer lockVersion,

            @NotBlank(message = CatalogText.INVALID_TITLE)
            @Size(max = CatalogText.MAX_TITLE, message = CatalogText.INVALID_TITLE)
            String title,

            @NotNull(message = CatalogText.REQUIRED_TEXT)
            @Size(max = 500, message = "Use até 500 letras.")
            String objective,

            @NotNull(message = INVALID_MINUTES)
            @Min(value = 1, message = INVALID_MINUTES)
            @Max(value = 60, message = INVALID_MINUTES)
            Integer estimatedMinutes,

            @NotNull(message = INVALID_XP)
            @Min(value = 0, message = INVALID_XP)
            @Max(value = 100, message = INVALID_XP)
            Integer xpReward,

            @NotNull(message = CatalogText.REQUIRED_TEXT)
            @Size(max = 100, message = "Uma lição pode ter até 100 blocos.")
            List<@NotNull @Valid ContentBlock> content,

            @NotNull(message = CatalogText.REQUIRED_TEXT)
            @Size(max = 30, message = "Uma lição pode ter até 30 referências.")
            List<@NotNull @Valid Reference> references,

            @NotNull(message = CatalogText.REQUIRED_TEXT)
            @Size(max = 50, message = "Uma lição pode ter até 50 questões.")
            List<@NotNull @Valid Question> questions) {

        private static final String INVALID_MINUTES = "Use um número de 1 a 60.";
        private static final String INVALID_XP = "Use um número de 0 a 100.";

        VersionInput {
            title = CatalogText.strip(title);
            objective = CatalogText.strip(objective);
        }
    }

    enum Decision {
        APPROVED,
        CHANGES_REQUESTED
    }

    enum Stage {
        TECHNICAL,
        PEDAGOGICAL,
        PUBLICATION
    }

    record ReviewInput(
            @NotNull(message = CatalogText.REQUIRED_OPTION) Decision decision,
            @Size(max = 2000, message = "O comentário precisa ter até 2.000 letras.") String comment) {

        ReviewInput {
            comment = CatalogText.stripToEmpty(comment);
        }
    }

    record Review(Stage stage, Decision decision, String comment, String reviewerName, Instant createdAt) {
    }

    /** A versão inteira, com o que a tela precisa para se situar: a trilha e a lição com as outras versões. */
    record AdminVersion(UUID id, UUID lessonId, UUID pathId, String pathTitle, AdminLesson lesson, int version,
            VersionStatus status, int lockVersion, String title, String objective, int estimatedMinutes, int xpReward,
            List<ContentBlock> content, List<Reference> references, List<Question> questions, List<Review> reviews,
            String authorName, Instant publishedAt) {
    }

    record QueueItem(UUID id, int version, VersionStatus status, String title, String pathTitle, String authorName,
            Instant updatedAt) {
    }

    private record Head(UUID lessonId, VersionStatus status, UUID authorId, String title) {
    }

    @Transactional(readOnly = true)
    AdminVersion get(UUID id) {
        List<Review> reviews = jdbc.sql("""
                        SELECT r.stage, r.decision, r.comment, u.name, r.created_at
                        FROM content_reviews r JOIN users u ON u.id = r.reviewer_id
                        WHERE r.lesson_version_id = :id ORDER BY r.created_at DESC, r.id""")
                .param("id", id)
                .query((row, number) -> new Review(Stage.valueOf(row.getString("stage")),
                        Decision.valueOf(row.getString("decision")), row.getString("comment"),
                        row.getString("name"), instant(row, "created_at")))
                .list();
        return jdbc.sql("""
                        SELECT v.*, m.path_id, p.title AS path_title, a.name AS author_name
                        FROM lesson_versions v JOIN lessons l ON l.id = v.lesson_id JOIN units u ON u.id = l.unit_id
                          JOIN modules m ON m.id = u.module_id JOIN learning_paths p ON p.id = m.path_id
                          JOIN users a ON a.id = v.author_id
                        WHERE v.id = :id""")
                .param("id", id)
                .query((row, number) -> {
                    UUID lessonId = row.getObject("lesson_id", UUID.class);
                    return new AdminVersion(id, lessonId, row.getObject("path_id", UUID.class),
                            row.getString("path_title"), index.get(lessonId), row.getInt("version"),
                            VersionStatus.valueOf(row.getString("status")), row.getInt("lock_version"),
                            row.getString("title"), row.getString("objective"), row.getInt("estimated_minutes"),
                            row.getInt("xp_reward"), json.readValue(row.getString("content"), BLOCKS),
                            json.readValue(row.getString("source_references"), REFERENCES), questions.of(id), reviews,
                            row.getString("author_name"), instant(row, "published_at"));
                })
                .optional().orElseThrow(CatalogText::notFound);
    }

    /** As que esperam há mais tempo vêm primeiro. */
    List<QueueItem> queue() {
        return jdbc.sql("""
                        SELECT v.id, v.version, v.status, v.title, p.title AS path_title, a.name, v.updated_at
                        FROM lesson_versions v JOIN lessons l ON l.id = v.lesson_id JOIN units u ON u.id = l.unit_id
                          JOIN modules m ON m.id = u.module_id JOIN learning_paths p ON p.id = m.path_id
                          JOIN users a ON a.id = v.author_id
                        WHERE v.status IN ('TECHNICAL_REVIEW', 'PEDAGOGICAL_REVIEW', 'APPROVED')
                        ORDER BY v.updated_at, v.id""")
                .query((row, number) -> new QueueItem(row.getObject("id", UUID.class), row.getInt("version"),
                        VersionStatus.valueOf(row.getString("status")), row.getString("title"),
                        row.getString("path_title"), row.getString("name"), instant(row, "updated_at")))
                .list();
    }

    @Transactional
    AdminVersion save(UUID id, VersionInput input, UUID actor) {
        UUID lessonId = head(id).lessonId();
        List<ContentBlock> content = withAltTexts(input.content(), lessonId);
        // Se outra pessoa salvou ou enviou para revisão antes, nenhuma linha combina e nada muda.
        int saved = jdbc.sql("""
                        UPDATE lesson_versions SET title = :title, objective = :objective,
                          estimated_minutes = :minutes, xp_reward = :xp, content = CAST(:content AS jsonb),
                          source_references = CAST(:references AS jsonb), lock_version = lock_version + 1,
                          updated_at = now()
                        WHERE id = :id AND status = 'DRAFT' AND lock_version = :lock""")
                .param("title", input.title())
                .param("objective", input.objective())
                .param("minutes", input.estimatedMinutes())
                .param("xp", input.xpReward())
                .param("content", json.writerFor(BLOCKS).writeValueAsString(content))
                .param("references", json.writeValueAsString(input.references()))
                .param("id", id)
                .param("lock", input.lockVersion())
                .update();
        if (saved == 0) {
            requireDraft(head(id));
            throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION",
                    "Outra pessoa salvou esta lição depois que você a abriu. Suas mudanças não foram salvas.");
        }
        questions.replace(id, lessonId, input.questions());
        publish(actor, "LESSON_DRAFT_SAVED", id, input.title());
        return get(id);
    }

    @Transactional
    AdminVersion submit(UUID id, UUID actor) {
        Head head = lock(id);
        requireDraft(head);
        List<FieldProblem> missing = missingFields(get(id));
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VERSION_INCOMPLETE",
                    "Falta preencher algumas coisas antes de enviar para revisão.", missing);
        }
        changeStatus(id, VersionStatus.TECHNICAL_REVIEW);
        publish(actor, "LESSON_SUBMITTED", id, head.title());
        return get(id);
    }

    /** Aprovar leva à etapa seguinte; pedir mudanças devolve para rascunho, de qualquer etapa. */
    @Transactional
    AdminVersion review(UUID id, ReviewInput input, UUID actor, boolean admin) {
        Head head = lock(id);
        boolean approved = input.decision() == Decision.APPROVED;
        Stage stage = switch (head.status()) {
            case TECHNICAL_REVIEW -> Stage.TECHNICAL;
            case PEDAGOGICAL_REVIEW -> Stage.PEDAGOGICAL;
            case APPROVED -> Stage.PUBLICATION;
            case DRAFT, PUBLISHED, ARCHIVED -> throw notInReview();
        };
        if (stage == Stage.PUBLICATION && approved) {
            throw notInReview();
        }
        if (stage == Stage.PUBLICATION && !admin) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Só um administrador pode devolver uma lição já aprovada.");
        }
        if (!approved && input.comment().isEmpty()) {
            throw ApiException.invalidField("comment", "Explique o que precisa mudar.");
        }
        if (approved && !properties.allowSelfReview() && head.authorId().equals(actor)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "SELF_REVIEW_DISABLED",
                    "Você escreveu esta versão. Outra pessoa precisa aprová-la.");
        }
        jdbc.sql("""
                        INSERT INTO content_reviews (lesson_version_id, stage, decision, comment, reviewer_id)
                        VALUES (:id, :stage, :decision, :comment, :reviewer)""")
                .param("id", id)
                .param("stage", stage.name())
                .param("decision", input.decision().name())
                .param("comment", input.comment())
                .param("reviewer", actor)
                .update();
        VersionStatus next = !approved ? VersionStatus.DRAFT
                : stage == Stage.TECHNICAL ? VersionStatus.PEDAGOGICAL_REVIEW : VersionStatus.APPROVED;
        changeStatus(id, next);
        publish(actor, approved ? "LESSON_REVIEW_APPROVED" : "LESSON_CHANGES_REQUESTED", id, head.title());
        return get(id);
    }

    /** Troca a versão no ar de uma vez só. Uma lição arquivada volta para a trilha. */
    @Transactional
    AdminVersion publish(UUID id, UUID actor) {
        Head head = lock(id);
        if (head.status() != VersionStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_APPROVED",
                    "Só dá para publicar uma versão aprovada nas duas revisões.");
        }
        jdbc.sql("""
                        UPDATE lesson_versions SET status = 'ARCHIVED', updated_at = now()
                        WHERE lesson_id = :lesson AND status = 'PUBLISHED'""")
                .param("lesson", head.lessonId())
                .update();
        jdbc.sql("""
                        UPDATE lesson_versions SET status = 'PUBLISHED', published_at = now(), published_by = :actor,
                          updated_at = now()
                        WHERE id = :id""")
                .param("actor", actor)
                .param("id", id)
                .update();
        int restored = jdbc.sql("UPDATE lessons SET archived_at = NULL WHERE id = :id AND archived_at IS NOT NULL")
                .param("id", head.lessonId())
                .update();
        if (restored > 0) {
            order.requireNoCycle();
        }
        publish(actor, "LESSON_PUBLISHED", id, head.title());
        return get(id);
    }

    /** Copia a versão no ar para um rascunho novo. Sem nenhuma no ar, copia a última. */
    @Transactional
    AdminVersion open(UUID lessonId, UUID actor) {
        paths.touch(paths.lockPathOfLesson(lessonId));
        UUID source = jdbc.sql("""
                        SELECT id FROM lesson_versions WHERE lesson_id = :lesson
                        ORDER BY status = 'PUBLISHED' DESC, version DESC LIMIT 1""")
                .param("lesson", lessonId)
                .query(UUID.class).single();
        UUID id;
        try {
            id = jdbc.sql("""
                            INSERT INTO lesson_versions (lesson_id, version, title, objective, estimated_minutes,
                              xp_reward, content, source_references, author_id)
                            SELECT lesson_id, (SELECT max(version) + 1 FROM lesson_versions WHERE lesson_id = :lesson),
                              title, objective, estimated_minutes, xp_reward, content, source_references, :author
                            FROM lesson_versions WHERE id = :source
                            RETURNING id""")
                    .param("lesson", lessonId)
                    .param("source", source)
                    .param("author", actor)
                    .query(UUID.class).single();
        } catch (DuplicateKeyException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "OPEN_VERSION_EXISTS",
                    "Esta lição já tem uma versão em preparo. Continue por ela.");
        }
        questions.copy(source, id);
        AdminVersion version = get(id);
        publish(actor, "LESSON_VERSION_CREATED", id, version.title());
        return version;
    }

    /** Uma imagem sem texto alternativo próprio usa o que foi dado no envio dela. */
    private List<ContentBlock> withAltTexts(List<ContentBlock> content, UUID lessonId) {
        List<ContentBlock> result = new ArrayList<>();
        for (ContentBlock block : content) {
            if (block instanceof ContentBlock.Image image) {
                String field = "content[" + result.size() + "].assetId";
                String original = assets.altText(image.assetId(), lessonId).orElseThrow(
                        () -> ApiException.invalidField(field, "Esta imagem não é desta lição. Envie-a de novo."));
                result.add(new ContentBlock.Image(image.assetId(), image.url(),
                        image.altText().isEmpty() ? original : image.altText(), image.caption()));
            } else {
                result.add(block);
            }
        }
        return result;
    }

    private static List<FieldProblem> missingFields(AdminVersion version) {
        List<FieldProblem> missing = new ArrayList<>();
        if (version.objective().isEmpty()) {
            missing.add(new FieldProblem("objective", "Diga o que o aluno vai aprender."));
        }
        if (version.content().isEmpty()) {
            missing.add(new FieldProblem("content", "Escreva ao menos um bloco."));
        }
        for (int i = 0; i < version.content().size(); i++) {
            String block = "content[" + i + "].";
            switch (version.content().get(i)) {
                case ContentBlock.Text text -> requireText(missing, block + "markdown", text.markdown());
                case ContentBlock.Code code -> requireText(missing, block + "code", code.code());
                case ContentBlock.Callout callout -> requireText(missing, block + "markdown", callout.markdown());
                // O envio e withAltTexts já garantem a imagem e o texto alternativo.
                case ContentBlock.Image _ -> {
                }
            }
        }
        for (int i = 0; i < version.references().size(); i++) {
            String reference = "references[" + i + "].";
            requireText(missing, reference + "title", version.references().get(i).title());
            requireText(missing, reference + "url", version.references().get(i).url());
        }
        missing.addAll(QuestionRules.missing(version.questions()));
        return missing;
    }

    private static void requireText(List<FieldProblem> missing, String field, String text) {
        if (text.isBlank()) {
            missing.add(new FieldProblem(field, CatalogText.REQUIRED_TEXT));
        }
    }

    private Head lock(UUID id) {
        paths.touch(paths.lockPathOfLesson(head(id).lessonId()));
        // Espera quem estiver salvando e só então lê a situação.
        jdbc.sql("SELECT id FROM lesson_versions WHERE id = :id FOR UPDATE").param("id", id)
                .query(UUID.class).optional().orElseThrow(CatalogText::notFound);
        return head(id);
    }

    private Head head(UUID id) {
        return jdbc.sql("SELECT lesson_id, status, author_id, title FROM lesson_versions WHERE id = :id")
                .param("id", id).query(Head.class).optional().orElseThrow(CatalogText::notFound);
    }

    private static void requireDraft(Head head) {
        if (head.status() != VersionStatus.DRAFT) {
            throw new ApiException(HttpStatus.CONFLICT, "VERSION_FROZEN",
                    "Esta versão não é mais um rascunho e não pode ser alterada.");
        }
    }

    private static ApiException notInReview() {
        return new ApiException(HttpStatus.CONFLICT, "NOT_IN_REVIEW",
                "A situação desta versão mudou. Recarregue a página para ver.");
    }

    private void changeStatus(UUID id, VersionStatus status) {
        jdbc.sql("UPDATE lesson_versions SET status = :status, updated_at = now() WHERE id = :id")
                .param("status", status.name())
                .param("id", id)
                .update();
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        OffsetDateTime time = row.getObject(column, OffsetDateTime.class);
        return time == null ? null : time.toInstant();
    }

    private void publish(UUID actor, String action, UUID id, String title) {
        events.publishEvent(new ContentChanged(actor, action, "LESSON_VERSION", id, Map.of("title", title)));
    }
}
