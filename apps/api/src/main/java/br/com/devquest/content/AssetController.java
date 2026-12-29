package br.com.devquest.content;

import br.com.devquest.content.Assets.AssetFile;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Entrega as imagens das lições a quem está conectado. */
@RestController
class AssetController {

    private static final Set<String> STAFF = Set.of("ROLE_CONTENT_EDITOR", "ROLE_CONTENT_REVIEWER", "ROLE_ADMIN");

    private final Assets assets;

    AssetController(Assets assets) {
        this.assets = assets;
    }

    @GetMapping("/api/v1/content-assets/{id}")
    ResponseEntity<byte[]> get(@PathVariable UUID id, Authentication user) {
        boolean staff = user.getAuthorities().stream().anyMatch(role -> STAFF.contains(role.getAuthority()));
        AssetFile file = assets.read(id, staff);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mimeType()))
                // O arquivo de um código nunca muda. private: só o navegador guarda, nunca um servidor no caminho.
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable())
                .body(file.bytes());
    }
}
