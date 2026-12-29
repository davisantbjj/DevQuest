package br.com.devquest.content;

import static br.com.devquest.content.LessonFlow.input;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.IntegrationTest;
import br.com.devquest.content.LessonFlow.Lesson;
import br.com.devquest.identity.AccountFlow;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Também liga a regra de que ninguém aprova a própria lição, que vem desligada. */
@IntegrationTest
@Import({AccountFlow.class, LessonFlow.class})
class AssetTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};

    @TempDir
    static Path folder;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountFlow accounts;

    @Autowired
    private LessonFlow lessons;

    private Cookie admin;
    private String unit;
    private Lesson lesson;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("devquest.content.assets-dir", () -> folder.toString());
        registry.add("devquest.content.allow-self-review", () -> "false");
    }

    @BeforeEach
    void preparaUmaLicao() throws Exception {
        admin = accounts.staffSession("ADMIN");
        unit = lessons.unitIn(lessons.path(admin), admin);
        lesson = lessons.lesson(unit, "Lição", admin);
    }

    @Test
    void imagemSoApareceParaOAlunoDepoisDePublicada() throws Exception {
        String body = LessonFlow.body(upload(PNG, " Um gato ", admin).andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/png"))
                .andExpect(jsonPath("$.altText").value("Um gato")));
        String url = JsonPath.read(body, "$.url");
        Map<String, Object> block = Map.of("type", "IMAGE", "assetId", JsonPath.read(body, "$.id"),
                "url", "https://exemplo.com/outra.png");
        lessons.save(lesson.version(), input(0, "Lição", block), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].altText").value("Um gato"))
                .andExpect(jsonPath("$.content[0].url").value(url));

        Cookie student = accounts.session(accounts.registerActive());
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).cookie(student)).andExpect(status().isNotFound());
        mvc.perform(get(url).cookie(admin)).andExpect(status().isOk()).andExpect(content().bytes(PNG))
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "max-age=31536000, private, immutable"));

        // Quem escreveu não aprova: outra pessoa precisa revisar.
        lessons.post("/lesson-versions/" + lesson.version() + "/submission", Map.of(), admin)
                .andExpect(status().isOk());
        lessons.post("/lesson-versions/" + lesson.version() + "/reviews", Map.of("decision", "APPROVED"), admin)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("SELF_REVIEW_DISABLED"));
        Cookie reviewer = accounts.staffSession("CONTENT_REVIEWER");
        for (int stage = 0; stage < 2; stage++) {
            lessons.post("/lesson-versions/" + lesson.version() + "/reviews", Map.of("decision", "APPROVED"), reviewer)
                    .andExpect(status().isOk());
        }
        lessons.post("/lesson-versions/" + lesson.version() + "/publication", Map.of(), admin)
                .andExpect(status().isOk());
        mvc.perform(get(url).cookie(student)).andExpect(status().isOk());
        // Uma imagem enviada e nunca usada continua escondida.
        String unused = JsonPath.read(LessonFlow.body(upload(PNG, "Sobra", admin)), "$.url");
        mvc.perform(get(unused).cookie(student)).andExpect(status().isNotFound());
    }

    @Test
    void confereOConteudoOTamanhoEOTextoAlternativo() throws Exception {
        for (byte[] file : List.of("<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8), new byte[0],
                "RIFF1234WAVE".getBytes(StandardCharsets.UTF_8))) {
            upload(file, "x", admin).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("file"));
        }
        upload(PNG, "  ", admin).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("altText"));
        upload(Arrays.copyOf(PNG, Assets.MAX_BYTES + 1), "x", admin).andExpect(status().isContentTooLarge());
        upload("RIFF1234WEBPVP8 ".getBytes(StandardCharsets.UTF_8), "x", admin).andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/webp"));
        upload(PNG, "x", accounts.staffSession("CONTENT_REVIEWER")).andExpect(status().isForbidden());
    }

    @Test
    void umaLicaoNaoUsaAImagemDeOutraEApagarLevaOArquivo() throws Exception {
        long before = files();
        String asset = JsonPath.read(LessonFlow.body(upload(PNG, "x", admin)), "$.id");
        assertThat(files()).isEqualTo(before + 1);
        Lesson other = lessons.lesson(unit, "Outra", admin);
        lessons.save(other.version(), input(0, "Outra", Map.of("type", "IMAGE", "assetId", asset)), admin)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("content[0].assetId"));
        lessons.send(HttpMethod.DELETE, "/lessons/" + lesson.id(), Map.of(), admin).andExpect(status().isNoContent());
        assertThat(files()).isEqualTo(before);
    }

    private ResultActions upload(byte[] bytes, String altText, Cookie user) throws Exception {
        return mvc.perform(multipart(LessonFlow.ADMIN + "/lessons/" + lesson.id() + "/assets")
                .file(new MockMultipartFile("file", "foto.png", "image/png", bytes))
                .param("altText", altText)
                .cookie(user, new Cookie("XSRF-TOKEN", "token"))
                .header("X-XSRF-TOKEN", "token"));
    }

    private static long files() throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.count();
        }
    }
}
