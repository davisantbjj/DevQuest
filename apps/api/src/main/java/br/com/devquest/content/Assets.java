package br.com.devquest.content;

import br.com.devquest.shared.error.ApiException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Imagens das lições. O banco guarda os dados e AssetStore, o arquivo. */
@Service
class Assets {

    static final int MAX_BYTES = 2 * 1024 * 1024;

    private final JdbcClient jdbc;
    private final AssetStore store;
    private final Paths paths;
    private final ApplicationEventPublisher events;

    Assets(JdbcClient jdbc, AssetStore store, Paths paths, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.store = store;
        this.paths = paths;
        this.events = events;
    }

    record Asset(UUID id, String url, String mimeType, int sizeBytes, String altText, String credit) {
    }

    record AssetFile(String mimeType, byte[] bytes) {
    }

    private record StoredFile(String storageKey, String mimeType) {
    }

    static String url(UUID id) {
        return "/api/v1/content-assets/" + id;
    }

    @Transactional
    Asset add(UUID lessonId, byte[] bytes, String altText, String credit, UUID actor) {
        paths.lockPathOfLesson(lessonId);
        String alt = CatalogText.stripToEmpty(altText);
        String author = CatalogText.stripToEmpty(credit);
        if (bytes.length > MAX_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "PAYLOAD_TOO_LARGE",
                    "A imagem precisa ter até 2 MB.");
        }
        if (alt.isEmpty()) {
            throw ApiException.invalidField("altText", "Descreva a imagem para quem não pode vê-la.");
        }
        if (alt.length() > ContentBlock.MAX_CAPTION) {
            throw ApiException.invalidField("altText", ContentBlock.LONG_CAPTION);
        }
        if (author.length() > ContentBlock.MAX_CAPTION) {
            throw ApiException.invalidField("credit", ContentBlock.LONG_CAPTION);
        }
        ImageType type = ImageType.of(bytes)
                .orElseThrow(() -> ApiException.invalidField("file", "Envie uma imagem PNG, JPEG ou WebP."));
        String key = UUID.randomUUID() + type.extension;
        // Registrado antes de gravar: se algo falhar depois, o arquivo não fica perdido na pasta.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    store.delete(key);
                }
            }
        });
        store.write(key, bytes);
        UUID id = jdbc.sql("""
                        INSERT INTO content_assets (lesson_id, storage_key, mime_type, size_bytes, alt_text, credit)
                        VALUES (:lesson, :key, :type, :size, :alt, :credit) RETURNING id""")
                .param("lesson", lessonId)
                .param("key", key)
                .param("type", type.mimeType)
                .param("size", bytes.length)
                .param("alt", alt)
                .param("credit", author)
                .query(UUID.class).single();
        events.publishEvent(new ContentChanged(actor, "LESSON_IMAGE_ADDED", "LESSON", lessonId,
                Map.of("assetId", id)));
        return new Asset(id, url(id), type.mimeType, bytes.length, alt, author);
    }

    /** A equipe vê todas; os outros, só as que estão em uma versão que já foi ao ar. */
    AssetFile read(UUID id, boolean staff) {
        StoredFile file = jdbc.sql("""
                        SELECT storage_key, mime_type FROM content_assets a
                        WHERE id = :id AND (:staff OR EXISTS (SELECT FROM lesson_versions v
                          WHERE v.lesson_id = a.lesson_id AND v.published_at IS NOT NULL AND v.content @>
                            jsonb_build_array(jsonb_build_object('type', 'IMAGE', 'assetId', a.id))))""")
                .param("id", id)
                .param("staff", staff)
                .query(StoredFile.class).optional().orElseThrow(CatalogText::notFound);
        return new AssetFile(file.mimeType(), store.read(file.storageKey()).orElseThrow(CatalogText::notFound));
    }

    /** Vazio se a imagem não for desta lição. */
    Optional<String> altText(UUID id, UUID lessonId) {
        return jdbc.sql("SELECT alt_text FROM content_assets WHERE id = :id AND lesson_id = :lesson")
                .param("id", id)
                .param("lesson", lessonId)
                .query(String.class).optional();
    }

    /** Os arquivos só somem depois que a transação confirma. */
    void deleteAllOf(UUID lessonId) {
        List<String> keys = jdbc.sql("DELETE FROM content_assets WHERE lesson_id = :id RETURNING storage_key")
                .param("id", lessonId).query(String.class).list();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                keys.forEach(store::delete);
            }
        });
    }
}
