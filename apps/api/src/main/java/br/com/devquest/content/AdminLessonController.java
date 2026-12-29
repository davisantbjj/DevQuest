package br.com.devquest.content;

import br.com.devquest.content.AdminCatalogController.TitleRequest;
import br.com.devquest.content.Assets.Asset;
import br.com.devquest.content.LessonIndex.AdminLesson;
import br.com.devquest.content.LessonVersions.AdminVersion;
import br.com.devquest.content.LessonVersions.QueueItem;
import br.com.devquest.content.LessonVersions.ReviewInput;
import br.com.devquest.content.LessonVersions.VersionInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Lições no painel. O editor escreve, o revisor aprova ou devolve, e só o administrador põe e tira do ar. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('CONTENT_EDITOR', 'ADMIN')")
class AdminLessonController {

    private static final String ANY_STAFF = "hasAnyRole('CONTENT_EDITOR', 'CONTENT_REVIEWER', 'ADMIN')";

    private final Lessons lessons;
    private final LessonVersions versions;
    private final Assets assets;

    AdminLessonController(Lessons lessons, LessonVersions versions, Assets assets) {
        this.lessons = lessons;
        this.versions = versions;
        this.assets = assets;
    }

    record PrerequisitesRequest(@NotNull List<@NotNull UUID> prerequisiteLessonIds) {
    }

    @PostMapping("/units/{id}/lessons")
    @ResponseStatus(HttpStatus.CREATED)
    AdminLesson create(@PathVariable UUID id, @Valid @RequestBody TitleRequest body, Authentication user) {
        return lessons.create(id, body.title(), id(user));
    }

    @PutMapping("/lessons/{id}/prerequisites")
    AdminLesson setPrerequisites(@PathVariable UUID id, @Valid @RequestBody PrerequisitesRequest body,
            Authentication user) {
        return lessons.setPrerequisites(id, body.prerequisiteLessonIds(), id(user));
    }

    @PostMapping("/lessons/{id}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    AdminVersion open(@PathVariable UUID id, Authentication user) {
        return versions.open(id, id(user));
    }

    @PostMapping("/lessons/{id}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void archive(@PathVariable UUID id, Authentication user) {
        lessons.archive(id, id(user));
    }

    @DeleteMapping("/lessons/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id, Authentication user) {
        lessons.delete(id, id(user));
    }

    @PostMapping("/lessons/{id}/assets")
    @ResponseStatus(HttpStatus.CREATED)
    Asset upload(@PathVariable UUID id, @RequestPart MultipartFile file,
            @RequestParam(required = false) String altText, @RequestParam(required = false) String credit,
            Authentication user) throws IOException {
        return assets.add(id, file.getBytes(), altText, credit, id(user));
    }

    @GetMapping("/lesson-versions/{id}")
    @PreAuthorize(ANY_STAFF)
    AdminVersion get(@PathVariable UUID id) {
        return versions.get(id);
    }

    @PutMapping("/lesson-versions/{id}")
    AdminVersion save(@PathVariable UUID id, @Valid @RequestBody VersionInput body, Authentication user) {
        return versions.save(id, body, id(user));
    }

    @PostMapping("/lesson-versions/{id}/submission")
    AdminVersion submit(@PathVariable UUID id, Authentication user) {
        return versions.submit(id, id(user));
    }

    @GetMapping("/review-queue")
    @PreAuthorize(ANY_STAFF)
    List<QueueItem> queue() {
        return versions.queue();
    }

    @PostMapping("/lesson-versions/{id}/reviews")
    @PreAuthorize("hasAnyRole('CONTENT_REVIEWER', 'ADMIN')")
    AdminVersion review(@PathVariable UUID id, @Valid @RequestBody ReviewInput body, Authentication user) {
        boolean admin = user.getAuthorities().stream().anyMatch(role -> "ROLE_ADMIN".equals(role.getAuthority()));
        return versions.review(id, body, id(user), admin);
    }

    @PostMapping("/lesson-versions/{id}/publication")
    @PreAuthorize("hasRole('ADMIN')")
    AdminVersion publish(@PathVariable UUID id, Authentication user) {
        return versions.publish(id, id(user));
    }

    private static UUID id(Authentication user) {
        return UUID.fromString(user.getName());
    }
}
