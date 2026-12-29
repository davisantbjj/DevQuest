package br.com.devquest.content;

import br.com.devquest.content.Areas.AdminArea;
import br.com.devquest.content.Areas.AreaInput;
import br.com.devquest.content.Journeys.AdminJourney;
import br.com.devquest.content.Journeys.JourneyInput;
import br.com.devquest.content.PathTree.AdminModule;
import br.com.devquest.content.PathTree.AdminPath;
import br.com.devquest.content.PathTree.AdminUnit;
import br.com.devquest.content.Paths.PathInput;
import br.com.devquest.content.Paths.StructureRequest;
import br.com.devquest.content.Skills.Skill;
import br.com.devquest.content.Skills.SkillInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Catálogo no painel. Editor e administrador mudam; o revisor só lê; publicar trilha é só do administrador. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('CONTENT_EDITOR', 'ADMIN')")
class AdminCatalogController {

    private static final String ANY_STAFF = "hasAnyRole('CONTENT_EDITOR', 'CONTENT_REVIEWER', 'ADMIN')";

    private final Areas areas;
    private final Journeys journeys;
    private final Paths paths;
    private final PathTree tree;
    private final Skills skills;

    AdminCatalogController(Areas areas, Journeys journeys, Paths paths, PathTree tree,
            Skills skills) {
        this.areas = areas;
        this.journeys = journeys;
        this.paths = paths;
        this.tree = tree;
        this.skills = skills;
    }

    record TitleRequest(
            @NotBlank(message = CatalogText.INVALID_TITLE)
            @Size(max = CatalogText.MAX_TITLE, message = CatalogText.INVALID_TITLE)
            String title) {

        TitleRequest {
            title = CatalogText.strip(title);
        }
    }

    record StatusRequest(@NotNull(message = CatalogText.REQUIRED_OPTION) PublicationStatus status) {
    }

    @GetMapping("/areas")
    @PreAuthorize(ANY_STAFF)
    List<AdminArea> listAreas() {
        return areas.list();
    }

    @PostMapping("/areas")
    @ResponseStatus(HttpStatus.CREATED)
    AdminArea createArea(@Valid @RequestBody AreaInput body, Authentication user) {
        return areas.create(body, id(user));
    }

    @PutMapping("/areas/{id}")
    AdminArea updateArea(@PathVariable UUID id, @Valid @RequestBody AreaInput body, Authentication user) {
        return areas.update(id, body, id(user));
    }

    @GetMapping("/skills")
    @PreAuthorize(ANY_STAFF)
    List<Skill> listSkills() {
        return skills.list();
    }

    @PostMapping("/skills")
    @ResponseStatus(HttpStatus.CREATED)
    Skill createSkill(@Valid @RequestBody SkillInput body, Authentication user) {
        return skills.create(body, id(user));
    }

    @PutMapping("/skills/{id}")
    Skill updateSkill(@PathVariable UUID id, @Valid @RequestBody SkillInput body, Authentication user) {
        return skills.update(id, body, id(user));
    }

    @GetMapping("/journeys")
    @PreAuthorize(ANY_STAFF)
    List<AdminJourney> listJourneys() {
        return journeys.list();
    }

    @PostMapping("/journeys")
    @ResponseStatus(HttpStatus.CREATED)
    AdminJourney createJourney(@Valid @RequestBody JourneyInput body, Authentication user) {
        return journeys.create(body, id(user));
    }

    @PutMapping("/journeys/{id}")
    AdminJourney updateJourney(@PathVariable UUID id, @Valid @RequestBody JourneyInput body, Authentication user) {
        return journeys.update(id, body, id(user));
    }

    @GetMapping("/learning-paths")
    @PreAuthorize(ANY_STAFF)
    List<AdminPath> listPaths() {
        return tree.all();
    }

    @PostMapping("/learning-paths")
    @ResponseStatus(HttpStatus.CREATED)
    AdminPath createPath(@Valid @RequestBody PathInput body, Authentication user) {
        return paths.create(body, id(user));
    }

    @GetMapping("/learning-paths/{id}")
    @PreAuthorize(ANY_STAFF)
    AdminPath getPath(@PathVariable UUID id) {
        return tree.get(id);
    }

    @PutMapping("/learning-paths/{id}")
    AdminPath updatePath(@PathVariable UUID id, @Valid @RequestBody PathInput body, Authentication user) {
        return paths.update(id, body, id(user));
    }

    @PutMapping("/learning-paths/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    AdminPath setPathStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest body, Authentication user) {
        return paths.setStatus(id, body.status(), id(user));
    }

    @PutMapping("/learning-paths/{id}/structure")
    AdminPath reorder(@PathVariable UUID id, @Valid @RequestBody StructureRequest body, Authentication user) {
        return paths.reorder(id, body, id(user));
    }

    @PostMapping("/learning-paths/{id}/modules")
    @ResponseStatus(HttpStatus.CREATED)
    AdminModule createModule(@PathVariable UUID id, @Valid @RequestBody TitleRequest body, Authentication user) {
        return paths.addModule(id, body.title(), id(user));
    }

    @PostMapping("/modules/{id}/units")
    @ResponseStatus(HttpStatus.CREATED)
    AdminUnit createUnit(@PathVariable UUID id, @Valid @RequestBody TitleRequest body, Authentication user) {
        return paths.addUnit(id, body.title(), id(user));
    }

    @PatchMapping("/modules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void renameModule(@PathVariable UUID id, @Valid @RequestBody TitleRequest body, Authentication user) {
        paths.renameModule(id, body.title(), id(user));
    }

    @DeleteMapping("/modules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteModule(@PathVariable UUID id, Authentication user) {
        paths.deleteModule(id, id(user));
    }

    @PatchMapping("/units/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void renameUnit(@PathVariable UUID id, @Valid @RequestBody TitleRequest body, Authentication user) {
        paths.renameUnit(id, body.title(), id(user));
    }

    @DeleteMapping("/units/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteUnit(@PathVariable UUID id, Authentication user) {
        paths.deleteUnit(id, id(user));
    }

    private static UUID id(Authentication user) {
        return UUID.fromString(user.getName());
    }
}
