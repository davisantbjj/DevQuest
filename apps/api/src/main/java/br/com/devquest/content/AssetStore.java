package br.com.devquest.content;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Guarda as imagens em uma pasta. Quando houver nuvem (parte 7), só esta classe muda. */
@Component
class AssetStore {

    private static final Logger log = LoggerFactory.getLogger(AssetStore.class);

    private final Path folder;

    AssetStore(ContentProperties properties) {
        this.folder = properties.assetsDir();
    }

    void write(String key, byte[] bytes) {
        try {
            Files.createDirectories(folder);
            Files.write(folder.resolve(key), bytes);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    Optional<byte[]> read(String key) {
        try {
            return Optional.of(Files.readAllBytes(folder.resolve(key)));
        } catch (NoSuchFileException ex) {
            log.error("Arquivo de imagem ausente: {}", key);
            return Optional.empty();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Um arquivo esquecido não atrapalha ninguém, por isso a falha só vai para o log. */
    void delete(String key) {
        try {
            Files.deleteIfExists(folder.resolve(key));
        } catch (IOException ex) {
            log.warn("Não foi possível apagar a imagem {}", key, ex);
        }
    }
}
