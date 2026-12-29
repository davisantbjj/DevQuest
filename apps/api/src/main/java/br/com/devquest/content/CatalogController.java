package br.com.devquest.content;

import br.com.devquest.content.Catalog.Area;
import br.com.devquest.content.Catalog.JourneyDetail;
import br.com.devquest.content.Catalog.JourneySummary;
import br.com.devquest.content.Catalog.PathDetail;
import br.com.devquest.content.Catalog.PathPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Catálogo público: não exige conta. */
@RestController
@RequestMapping("/api/v1")
class CatalogController {

    private final Catalog catalog;

    CatalogController(Catalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/learning-areas")
    List<Area> areas() {
        return catalog.areas();
    }

    @GetMapping("/learning-paths")
    PathPage paths(@RequestParam(required = false) UUID areaId,
            @RequestParam(required = false) Level difficulty,
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.paths(areaId, difficulty, q, page, size);
    }

    @GetMapping("/learning-paths/{slug}")
    PathDetail path(@PathVariable String slug) {
        return catalog.path(slug).orElseThrow(CatalogText::notFound);
    }

    @GetMapping("/journeys")
    List<JourneySummary> journeys() {
        return catalog.journeys();
    }

    @GetMapping("/journeys/{slug}")
    JourneyDetail journey(@PathVariable String slug) {
        return catalog.journey(slug).orElseThrow(CatalogText::notFound);
    }
}
