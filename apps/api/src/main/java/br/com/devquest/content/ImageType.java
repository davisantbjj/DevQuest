package br.com.devquest.content;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

/** Reconhece a imagem pelos primeiros bytes. O nome e o tipo que o navegador informa podem mentir. */
enum ImageType {
    PNG("image/png", ".png"),
    JPEG("image/jpeg", ".jpg"),
    WEBP("image/webp", ".webp");

    private static final byte[] PNG_START = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] JPEG_START = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] RIFF = "RIFF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] WEBP_MARK = "WEBP".getBytes(StandardCharsets.US_ASCII);

    final String mimeType;
    final String extension;

    ImageType(String mimeType, String extension) {
        this.mimeType = mimeType;
        this.extension = extension;
    }

    static Optional<ImageType> of(byte[] bytes) {
        if (has(bytes, 0, PNG_START)) {
            return Optional.of(PNG);
        }
        if (has(bytes, 0, JPEG_START)) {
            return Optional.of(JPEG);
        }
        return has(bytes, 0, RIFF) && has(bytes, 8, WEBP_MARK) ? Optional.of(WEBP) : Optional.empty();
    }

    private static boolean has(byte[] bytes, int from, byte[] expected) {
        int to = from + expected.length;
        return bytes.length >= to && Arrays.equals(bytes, from, to, expected, 0, expected.length);
    }
}
