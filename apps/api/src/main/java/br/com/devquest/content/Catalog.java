package br.com.devquest.content;

import br.com.devquest.content.PathTree.AdminPath;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * O que qualquer visitante vê. Uma trilha só aparece se ela e a área dela estiverem publicadas, e uma jornada,
 * se tiver ao menos uma trilha visível.
 */
@Repository
class Catalog {

    private static final String VISIBLE = """
            FROM learning_paths p JOIN learning_areas a ON a.id = p.area_id AND a.status = 'PUBLISHED'
            """;
    /** Tira os acentos, como faz CatalogText.searchPattern com o que a pessoa digitou. */
    private static final String SEARCH = """
             AND translate(lower(p.title || ' ' || p.description), 'áàâãäéèêëíìîïóòôõöúùûüçñ',
               'aaaaaeeeeiiiiooooouuuucn') LIKE :q
            """;
    private static final String COLUMNS = "SELECT p.id, p.slug, p.title, p.description, p.area_id, p.difficulty ";

    private final JdbcClient jdbc;
    private final PathTree tree;

    Catalog(JdbcClient jdbc, PathTree tree) {
        this.jdbc = jdbc;
        this.tree = tree;
    }

    record Area(UUID id, String slug, String title, String description) {
    }

    /** As lições chegam na parte 4 e a matrícula, na 6; até lá os números são zero e a matrícula é nula. */
    record PathSummary(UUID id, String slug, String title, String description, UUID areaId, Level difficulty,
            int estimatedMinutes, int lessonCount, Object enrollment) {
    }

    record PageInfo(int page, int size, long totalItems, long totalPages) {
    }

    record PathPage(List<PathSummary> items, PageInfo page) {
    }

    record Prerequisite(UUID id, String title, boolean met) {
    }

    record UnitNode(UUID id, String title, List<Object> lessons) {
    }

    record ModuleNode(UUID id, String title, List<UnitNode> units) {
    }

    record PathDetail(PathSummary path, List<Prerequisite> prerequisites, List<ModuleNode> modules) {
    }

    record JourneySummary(UUID id, String slug, String title, String description, int pathCount,
            int estimatedMinutes) {
    }

    record JourneyDetail(JourneySummary journey, List<PathSummary> paths) {
    }

    private record PathRow(UUID id, String slug, String title, String description, UUID areaId, Level difficulty) {

        PathSummary summary() {
            return new PathSummary(id, slug, title, description, areaId, difficulty, 0, 0, null);
        }
    }

    private record JourneyRow(UUID id, String slug, String title, String description, int pathCount) {

        JourneySummary summary() {
            return new JourneySummary(id, slug, title, description, pathCount, 0);
        }
    }

    List<Area> areas() {
        return jdbc.sql("""
                        SELECT id, slug, title, description FROM learning_areas
                        WHERE status = 'PUBLISHED' ORDER BY title, id""")
                .query(Area.class).list();
    }

    /** Da mais fácil para a mais difícil; no mesmo nível, na ordem em que foram criadas. */
    PathPage paths(UUID areaId, Level difficulty, String q, int page, int size) {
        String where = "WHERE p.status = 'PUBLISHED'"
                + (areaId == null ? "" : " AND p.area_id = :area")
                + (difficulty == null ? "" : " AND p.difficulty = :difficulty")
                + (q == null || q.isBlank() ? "" : SEARCH);
        long total = filter(jdbc.sql("SELECT count(*) " + VISIBLE + where), areaId, difficulty, q)
                .query(Long.class).single();
        List<PathSummary> items = filter(jdbc.sql(COLUMNS + VISIBLE + where + """
                         ORDER BY array_position(ARRAY['BEGINNER', 'BASIC', 'INTERMEDIATE', 'ADVANCED'], p.difficulty),
                           p.created_at, p.id
                        LIMIT :size OFFSET :offset"""), areaId, difficulty, q)
                .param("size", size)
                .param("offset", (long) page * size)
                .query(PathRow.class).list().stream().map(PathRow::summary).toList();
        return new PathPage(items, new PageInfo(page, size, total, (total + size - 1) / size));
    }

    Optional<PathDetail> path(String slug) {
        return jdbc.sql(COLUMNS + VISIBLE + "WHERE p.status = 'PUBLISHED' AND p.slug = :slug").param("slug", slug)
                .query(PathRow.class).optional().map(this::detail);
    }

    List<JourneySummary> journeys() {
        return journeyRows("").query(JourneyRow.class).list().stream().map(JourneyRow::summary).toList();
    }

    Optional<JourneyDetail> journey(String slug) {
        return journeyRows("AND j.slug = :slug").param("slug", slug).query(JourneyRow.class).optional()
                .map(journey -> new JourneyDetail(journey.summary(), jdbc.sql(COLUMNS + VISIBLE + """
                                  JOIN journey_paths jp ON jp.path_id = p.id AND jp.journey_id = :id
                                WHERE p.status = 'PUBLISHED' ORDER BY jp.position""")
                        .param("id", journey.id())
                        .query(PathRow.class).list().stream().map(PathRow::summary).toList()));
    }

    private JdbcClient.StatementSpec journeyRows(String filter) {
        return jdbc.sql("""
                SELECT j.id, j.slug, j.title, j.description, count(*) AS path_count
                FROM journeys j
                  JOIN journey_paths jp ON jp.journey_id = j.id
                  JOIN learning_paths p ON p.id = jp.path_id AND p.status = 'PUBLISHED'
                  JOIN learning_areas a ON a.id = p.area_id AND a.status = 'PUBLISHED'
                WHERE j.status = 'PUBLISHED' %s
                GROUP BY j.id ORDER BY j.title, j.id""".formatted(filter));
    }

    private PathDetail detail(PathRow path) {
        AdminPath full = tree.get(path.id());
        List<Prerequisite> prerequisites = jdbc.sql("SELECT p.id, p.title, false AS met " + VISIBLE + """
                          JOIN path_prerequisites r ON r.prerequisite_path_id = p.id AND r.path_id = :id
                        WHERE p.status = 'PUBLISHED' ORDER BY p.title, p.id""")
                .param("id", path.id())
                .query(Prerequisite.class).list();
        List<ModuleNode> modules = full.modules().stream()
                .map(module -> new ModuleNode(module.id(), module.title(), module.units().stream()
                        .map(unit -> new UnitNode(unit.id(), unit.title(), List.of())).toList()))
                .toList();
        return new PathDetail(path.summary(), prerequisites, modules);
    }

    private static JdbcClient.StatementSpec filter(JdbcClient.StatementSpec sql, UUID areaId, Level difficulty,
            String q) {
        JdbcClient.StatementSpec filtered = sql;
        if (areaId != null) {
            filtered = filtered.param("area", areaId);
        }
        if (difficulty != null) {
            filtered = filtered.param("difficulty", difficulty.name());
        }
        if (q != null && !q.isBlank()) {
            filtered = filtered.param("q", CatalogText.searchPattern(q));
        }
        return filtered;
    }
}
