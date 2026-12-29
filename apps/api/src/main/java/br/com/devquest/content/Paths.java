package br.com.devquest.content;

import br.com.devquest.content.LessonIndex.AdminLesson;
import br.com.devquest.content.PathTree.AdminModule;
import br.com.devquest.content.PathTree.AdminPath;
import br.com.devquest.content.PathTree.AdminUnit;
import br.com.devquest.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Trilhas do painel, com a ordem de módulos, unidades e lições. Quem muda a árvore segura a linha da trilha até o fim. */
@Service
class Paths {

    private final JdbcClient jdbc;
    private final PathTree tree;
    private final LessonOrder lessonOrder;
    private final ApplicationEventPublisher events;

    Paths(JdbcClient jdbc, PathTree tree, LessonOrder lessonOrder, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.tree = tree;
        this.lessonOrder = lessonOrder;
        this.events = events;
    }

    record PathInput(
            @NotNull(message = CatalogText.REQUIRED_OPTION) UUID areaId,

            @NotNull(message = CatalogText.INVALID_SLUG)
            @Pattern(regexp = CatalogText.SLUG, message = CatalogText.INVALID_SLUG)
            @Size(max = CatalogText.MAX_SLUG, message = CatalogText.INVALID_SLUG)
            String slug,

            @NotBlank(message = CatalogText.INVALID_TITLE)
            @Size(max = CatalogText.MAX_TITLE, message = CatalogText.INVALID_TITLE)
            String title,

            @Size(max = CatalogText.MAX_DESCRIPTION, message = CatalogText.LONG_DESCRIPTION)
            String description,

            @NotNull(message = CatalogText.REQUIRED_OPTION) Level difficulty,

            @NotNull List<@NotNull UUID> prerequisitePathIds) {

        PathInput {
            slug = CatalogText.strip(slug);
            title = CatalogText.strip(title);
            description = CatalogText.stripToEmpty(description);
        }
    }

    record StructureRequest(@NotNull List<@NotNull @Valid ModuleOrder> modules) {
    }

    record ModuleOrder(@NotNull UUID id, @NotNull List<@NotNull @Valid UnitOrder> units) {
    }

    record UnitOrder(@NotNull UUID id, @NotNull List<@NotNull UUID> lessonIds) {
    }

    @Transactional
    AdminPath create(PathInput input, UUID actor) {
        checkReferences(input);
        UUID id;
        try {
            id = jdbc.sql("""
                            INSERT INTO learning_paths (area_id, slug, title, description, difficulty)
                            VALUES (:area, :slug, :title, :description, :difficulty) RETURNING id""")
                    .param("area", input.areaId())
                    .param("slug", input.slug())
                    .param("title", input.title())
                    .param("description", input.description())
                    .param("difficulty", input.difficulty().name())
                    .query(UUID.class).single();
        } catch (DuplicateKeyException ex) {
            throw CatalogText.slugTaken();
        }
        savePrerequisites(id, input.prerequisitePathIds());
        publish(actor, "PATH_CREATED", "LEARNING_PATH", id, Map.of("title", input.title()));
        return tree.get(id);
    }

    @Transactional
    AdminPath update(UUID id, PathInput input, UUID actor) {
        // Uma mudança de pré-requisitos por vez: duas simultâneas poderiam fechar um ciclo sem se verem.
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('devquest.path-prerequisites'))").query().listOfRows();
        lock(id);
        checkReferences(input);
        checkCycle(id, input.prerequisitePathIds());
        try {
            jdbc.sql("""
                            UPDATE learning_paths SET area_id = :area, slug = :slug, title = :title,
                              description = :description, difficulty = :difficulty, updated_at = now()
                            WHERE id = :id""")
                    .param("area", input.areaId())
                    .param("slug", input.slug())
                    .param("title", input.title())
                    .param("description", input.description())
                    .param("difficulty", input.difficulty().name())
                    .param("id", id)
                    .update();
        } catch (DuplicateKeyException ex) {
            throw CatalogText.slugTaken();
        }
        jdbc.sql("DELETE FROM path_prerequisites WHERE path_id = :id").param("id", id).update();
        savePrerequisites(id, input.prerequisitePathIds());
        publish(actor, "PATH_UPDATED", "LEARNING_PATH", id, Map.of("title", input.title()));
        return tree.get(id);
    }

    /** Publicar exige ao menos uma lição no ar, para o aluno não abrir uma trilha vazia. */
    @Transactional
    AdminPath setStatus(UUID id, PublicationStatus status, UUID actor) {
        lock(id);
        AdminPath before = tree.get(id);
        if (before.status() == status) {
            return before;
        }
        if (status == PublicationStatus.PUBLISHED && !hasPublishedLesson(before)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PATH_WITHOUT_PUBLISHED_LESSON",
                    "Publique ao menos uma lição antes de publicar a trilha.");
        }
        jdbc.sql("UPDATE learning_paths SET status = :status, updated_at = now() WHERE id = :id")
                .param("status", status.name())
                .param("id", id)
                .update();
        publish(actor, "PATH_STATUS_CHANGED", "LEARNING_PATH", id,
                Map.of("title", before.title(), "from", before.status().name(), "to", status.name()));
        return tree.get(id);
    }

    @Transactional
    AdminPath reorder(UUID id, StructureRequest order, UUID actor) {
        lock(id);
        checkSameItems(tree.get(id), order);
        // As posições só são conferidas no fim da transação, por isso podem se repetir no caminho.
        int modulePosition = 0;
        for (ModuleOrder module : order.modules()) {
            jdbc.sql("UPDATE modules SET position = :position WHERE id = :id")
                    .param("position", ++modulePosition)
                    .param("id", module.id())
                    .update();
            int unitPosition = 0;
            for (UnitOrder unit : module.units()) {
                jdbc.sql("UPDATE units SET module_id = :module, position = :position WHERE id = :id")
                        .param("module", module.id())
                        .param("position", ++unitPosition)
                        .param("id", unit.id())
                        .update();
                int lessonPosition = 0;
                for (UUID lesson : unit.lessonIds()) {
                    jdbc.sql("UPDATE lessons SET unit_id = :unit, position = :position WHERE id = :id")
                            .param("unit", unit.id())
                            .param("position", ++lessonPosition)
                            .param("id", lesson)
                            .update();
                }
            }
        }
        lessonOrder.requireNoCycle();
        touch(id);
        AdminPath after = tree.get(id);
        publish(actor, "PATH_REORDERED", "LEARNING_PATH", id, Map.of("title", after.title()));
        return after;
    }

    @Transactional
    AdminModule addModule(UUID pathId, String title, UUID actor) {
        lock(pathId);
        UUID id = jdbc.sql("""
                        INSERT INTO modules (path_id, title, position)
                        SELECT :path, :title, coalesce(max(position), 0) + 1 FROM modules WHERE path_id = :path
                        RETURNING id""")
                .param("path", pathId)
                .param("title", title)
                .query(UUID.class).single();
        touch(pathId);
        publish(actor, "MODULE_CREATED", "MODULE", id, Map.of("title", title, "pathId", pathId));
        return new AdminModule(id, title, List.of());
    }

    @Transactional
    AdminUnit addUnit(UUID moduleId, String title, UUID actor) {
        UUID pathId = lockPathOfModule(moduleId);
        UUID id = jdbc.sql("""
                        INSERT INTO units (module_id, title, position)
                        SELECT :module, :title, coalesce(max(position), 0) + 1 FROM units WHERE module_id = :module
                        RETURNING id""")
                .param("module", moduleId)
                .param("title", title)
                .query(UUID.class).single();
        touch(pathId);
        publish(actor, "UNIT_CREATED", "UNIT", id, Map.of("title", title, "pathId", pathId));
        return new AdminUnit(id, title, List.of());
    }

    @Transactional
    void renameModule(UUID id, String title, UUID actor) {
        UUID pathId = lockPathOfModule(id);
        jdbc.sql("UPDATE modules SET title = :title WHERE id = :id").param("title", title).param("id", id).update();
        touch(pathId);
        publish(actor, "MODULE_RENAMED", "MODULE", id, Map.of("title", title, "pathId", pathId));
    }

    @Transactional
    void renameUnit(UUID id, String title, UUID actor) {
        UUID pathId = lockPathOfUnit(id);
        jdbc.sql("UPDATE units SET title = :title WHERE id = :id").param("title", title).param("id", id).update();
        touch(pathId);
        publish(actor, "UNIT_RENAMED", "UNIT", id, Map.of("title", title, "pathId", pathId));
    }

    @Transactional
    void deleteModule(UUID id, UUID actor) {
        UUID pathId = lockPathOfModule(id);
        boolean hasUnits = jdbc.sql("SELECT EXISTS (SELECT FROM units WHERE module_id = :id)").param("id", id)
                .query(Boolean.class).single();
        if (hasUnits) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_EMPTY", "Apague antes as unidades deste módulo.");
        }
        String title = jdbc.sql("DELETE FROM modules WHERE id = :id RETURNING title").param("id", id)
                .query(String.class).single();
        touch(pathId);
        publish(actor, "MODULE_DELETED", "MODULE", id, Map.of("title", title, "pathId", pathId));
    }

    @Transactional
    void deleteUnit(UUID id, UUID actor) {
        UUID pathId = lockPathOfUnit(id);
        boolean hasLessons = jdbc.sql("SELECT EXISTS (SELECT FROM lessons WHERE unit_id = :id)").param("id", id)
                .query(Boolean.class).single();
        if (hasLessons) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_EMPTY",
                    "Esta unidade tem lições. Apague-as ou mova-as para outra unidade antes.");
        }
        String title = jdbc.sql("DELETE FROM units WHERE id = :id RETURNING title").param("id", id)
                .query(String.class).single();
        touch(pathId);
        publish(actor, "UNIT_DELETED", "UNIT", id, Map.of("title", title, "pathId", pathId));
    }

    static void requireExisting(JdbcClient jdbc, Collection<UUID> pathIds) {
        if (pathIds.isEmpty()) {
            return;
        }
        int found = jdbc.sql("SELECT count(*) FROM learning_paths WHERE id IN (:ids)").param("ids", pathIds)
                .query(Integer.class).single();
        if (found != new HashSet<>(pathIds).size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PATH_NOT_FOUND", "Uma das trilhas escolhidas não existe.");
        }
    }

    private void checkReferences(PathInput input) {
        boolean areaExists = jdbc.sql("SELECT EXISTS (SELECT FROM learning_areas WHERE id = :id)")
                .param("id", input.areaId()).query(Boolean.class).single();
        if (!areaExists) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AREA_NOT_FOUND", "A área escolhida não existe.");
        }
        requireExisting(jdbc, input.prerequisitePathIds());
    }

    private void checkCycle(UUID id, List<UUID> prerequisites) {
        if (prerequisites.isEmpty()) {
            return;
        }
        boolean cycle = jdbc.sql("""
                        WITH RECURSIVE needed (id) AS (
                          SELECT id FROM learning_paths WHERE id IN (:prerequisites)
                          UNION
                          SELECT p.prerequisite_path_id FROM path_prerequisites p JOIN needed n ON p.path_id = n.id
                          WHERE p.path_id <> :id
                        )
                        SELECT EXISTS (SELECT FROM needed WHERE id = :id)""")
                .param("prerequisites", prerequisites)
                .param("id", id)
                .query(Boolean.class).single();
        if (cycle) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PREREQUISITE_CYCLE",
                    "Uma das trilhas escolhidas já exige esta, direta ou indiretamente.");
        }
    }

    private void savePrerequisites(UUID id, List<UUID> prerequisites) {
        for (UUID prerequisite : new HashSet<>(prerequisites)) {
            jdbc.sql("INSERT INTO path_prerequisites (path_id, prerequisite_path_id) VALUES (:id, :prerequisite)")
                    .param("id", id)
                    .param("prerequisite", prerequisite)
                    .update();
        }
    }

    /** A nova ordem precisa ter cada item uma vez só. Se faltar ou sobrar um, a tela estava desatualizada. */
    private static void checkSameItems(AdminPath current, StructureRequest order) {
        List<UUID> modules = order.modules().stream().map(ModuleOrder::id).toList();
        List<UUID> units = new ArrayList<>();
        List<UUID> lessons = new ArrayList<>();
        for (ModuleOrder module : order.modules()) {
            for (UnitOrder unit : module.units()) {
                units.add(unit.id());
                lessons.addAll(unit.lessonIds());
            }
        }
        List<UUID> currentModules = current.modules().stream().map(AdminModule::id).toList();
        List<AdminUnit> currentUnits = current.modules().stream().flatMap(module -> module.units().stream()).toList();
        List<UUID> currentLessons = currentUnits.stream()
                .flatMap(unit -> unit.lessons().stream()).map(AdminLesson::id).toList();
        if (!sameItems(modules, currentModules) || !sameItems(units, currentUnits.stream().map(AdminUnit::id).toList())
                || !sameItems(lessons, currentLessons)) {
            throw new ApiException(HttpStatus.CONFLICT, "STRUCTURE_MISMATCH",
                    "A trilha mudou desde que você abriu a página. Confira a ordem e tente de novo.");
        }
    }

    private static boolean hasPublishedLesson(AdminPath path) {
        return path.modules().stream().flatMap(module -> module.units().stream())
                .flatMap(unit -> unit.lessons().stream()).flatMap(lesson -> lesson.versions().stream())
                .anyMatch(version -> version.status() == VersionStatus.PUBLISHED);
    }

    private static boolean sameItems(List<UUID> sent, List<UUID> current) {
        return sent.size() == current.size() && Set.copyOf(sent).equals(Set.copyOf(current));
    }

    private void lock(UUID pathId) {
        jdbc.sql("SELECT id FROM learning_paths WHERE id = :id FOR UPDATE").param("id", pathId)
                .query(UUID.class).optional().orElseThrow(CatalogText::notFound);
    }

    private UUID lockPathOfModule(UUID moduleId) {
        UUID pathId = jdbc.sql("SELECT path_id FROM modules WHERE id = :id").param("id", moduleId)
                .query(UUID.class).optional().orElseThrow(CatalogText::notFound);
        lock(pathId);
        // Pode ter sido apagado enquanto esta transação esperava a vez.
        jdbc.sql("SELECT id FROM modules WHERE id = :id").param("id", moduleId)
                .query(UUID.class).optional().orElseThrow(CatalogText::notFound);
        return pathId;
    }

    UUID lockPathOfUnit(UUID unitId) {
        UUID pathId = jdbc.sql("SELECT m.path_id FROM units u JOIN modules m ON m.id = u.module_id WHERE u.id = :id")
                .param("id", unitId).query(UUID.class).optional().orElseThrow(CatalogText::notFound);
        lock(pathId);
        jdbc.sql("SELECT id FROM units WHERE id = :id").param("id", unitId)
                .query(UUID.class).optional().orElseThrow(CatalogText::notFound);
        return pathId;
    }

    /** Uma lição nunca muda de trilha, só de unidade. */
    UUID lockPathOfLesson(UUID lessonId) {
        UUID pathId = jdbc.sql("""
                        SELECT m.path_id FROM lessons l JOIN units u ON u.id = l.unit_id
                          JOIN modules m ON m.id = u.module_id WHERE l.id = :id""")
                .param("id", lessonId).query(UUID.class).optional().orElseThrow(CatalogText::notFound);
        lock(pathId);
        jdbc.sql("SELECT id FROM lessons WHERE id = :id").param("id", lessonId)
                .query(UUID.class).optional().orElseThrow(CatalogText::notFound);
        return pathId;
    }

    void touch(UUID pathId) {
        jdbc.sql("UPDATE learning_paths SET updated_at = now() WHERE id = :id").param("id", pathId).update();
    }

    private void publish(UUID actor, String action, String targetType, UUID targetId, Map<String, Object> metadata) {
        events.publishEvent(new ContentChanged(actor, action, targetType, targetId, metadata));
    }
}
