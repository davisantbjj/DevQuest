package br.com.devquest.content;

import br.com.devquest.content.LessonIndex.AdminLesson;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Lê trilhas com módulos, unidades e lições em ordem, em poucas consultas, para uma trilha ou para todas. */
@Repository
class PathTree {

    private final JdbcClient jdbc;
    private final LessonIndex lessons;

    PathTree(JdbcClient jdbc, LessonIndex lessons) {
        this.jdbc = jdbc;
        this.lessons = lessons;
    }

    record AdminPath(UUID id, UUID areaId, String slug, String title, String description, Level difficulty,
            PublicationStatus status, List<UUID> prerequisitePathIds, List<AdminModule> modules) {
    }

    record AdminModule(UUID id, String title, List<AdminUnit> units) {
    }

    record AdminUnit(UUID id, String title, List<AdminLesson> lessons) {
    }

    private record PathRow(UUID id, UUID areaId, String slug, String title, String description, Level difficulty,
            PublicationStatus status) {
    }

    private record ModuleRow(UUID id, UUID pathId, String title) {
    }

    private record UnitRow(UUID id, UUID moduleId, String title) {
    }

    private record PrerequisiteRow(UUID pathId, UUID prerequisitePathId) {
    }

    AdminPath get(UUID id) {
        return load(id).stream().findFirst().orElseThrow(CatalogText::notFound);
    }

    List<AdminPath> all() {
        return load(null);
    }

    private List<AdminPath> load(UUID id) {
        Map<UUID, List<AdminLesson>> lessonsByUnit = lessons.byUnit(id);
        Map<UUID, List<AdminUnit>> units = new HashMap<>();
        query("""
                SELECT u.id, u.module_id, u.title FROM units u JOIN modules m ON m.id = u.module_id
                WHERE m.path_id = :id OR :all ORDER BY u.position""", id, UnitRow.class)
                .forEach(unit -> units.computeIfAbsent(unit.moduleId(), key -> new ArrayList<>())
                        .add(new AdminUnit(unit.id(), unit.title(),
                                lessonsByUnit.getOrDefault(unit.id(), List.of()))));
        Map<UUID, List<AdminModule>> modules = new HashMap<>();
        query("SELECT id, path_id, title FROM modules WHERE path_id = :id OR :all ORDER BY position", id,
                ModuleRow.class)
                .forEach(module -> modules.computeIfAbsent(module.pathId(), key -> new ArrayList<>())
                        .add(new AdminModule(module.id(), module.title(),
                                units.getOrDefault(module.id(), List.of()))));
        Map<UUID, List<UUID>> prerequisites = query("""
                SELECT r.path_id, r.prerequisite_path_id FROM path_prerequisites r
                  JOIN learning_paths p ON p.id = r.prerequisite_path_id
                WHERE r.path_id = :id OR :all ORDER BY p.title, p.id""", id, PrerequisiteRow.class).stream()
                .collect(Collectors.groupingBy(PrerequisiteRow::pathId,
                        Collectors.mapping(PrerequisiteRow::prerequisitePathId, Collectors.toList())));
        return query("""
                SELECT id, area_id, slug, title, description, difficulty, status FROM learning_paths
                WHERE id = :id OR :all ORDER BY title, id""", id, PathRow.class).stream()
                .map(path -> new AdminPath(path.id(), path.areaId(), path.slug(), path.title(), path.description(),
                        path.difficulty(), path.status(), prerequisites.getOrDefault(path.id(), List.of()),
                        modules.getOrDefault(path.id(), List.of())))
                .toList();
    }

    private <T> List<T> query(String sql, UUID id, Class<T> type) {
        return jdbc.sql(sql).param("id", id, Types.OTHER).param("all", id == null).query(type).list();
    }
}
