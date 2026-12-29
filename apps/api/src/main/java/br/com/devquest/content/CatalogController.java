package br.com.devquest.content;

import br.com.devquest.content.Catalog.Area;
import br.com.devquest.content.Catalog.JourneySummary;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Listas públicas do catálogo, iguais para todos. As que mudam com o progresso ficam em progress. */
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

    @GetMapping("/journeys")
    List<JourneySummary> journeys() {
        return catalog.journeys();
    }
}
