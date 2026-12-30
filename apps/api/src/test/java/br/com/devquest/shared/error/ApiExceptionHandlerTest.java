package br.com.devquest.shared.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.devquest.shared.web.RequestLogFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = ApiExceptionHandlerTest.SampleController.class, excludeAutoConfiguration = {
        SecurityAutoConfiguration.class, ServletWebSecurityAutoConfiguration.class,
        UserDetailsServiceAutoConfiguration.class})
@Import({ApiExceptionHandlerTest.SampleController.class, RequestLogFilter.class})
@ExtendWith(OutputCaptureExtension.class)
class ApiExceptionHandlerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void erroDeRegraLevaOCodigoEAMensagem() throws Exception {
        mvc.perform(get("/sample/rule"))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflito com o estado atual"))
                .andExpect(jsonPath("$.code").value("NOT_EMPTY"))
                .andExpect(jsonPath("$.detail").value("O módulo ainda tem lições."));
    }

    @Test
    void validacaoListaOsCampos() throws Exception {
        mvc.perform(post("/sample").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty());
    }

    @Test
    void jsonQuebradoNaoVazaOTextoOriginal() throws Exception {
        mvc.perform(post("/sample").contentType(MediaType.APPLICATION_JSON).content("{ana@exemplo.com"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(content().string(not(containsString("ana@"))));
    }

    @Test
    void enderecoInexistenteUsaOMesmoFormato() throws Exception {
        mvc.perform(get("/nao-existe"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    /** Virar erro no log dispararia um aviso a cada pessoa que troca de página depressa. */
    @Test
    void quemSaiAntesDaRespostaNaoViraErroNoLog(CapturedOutput output) throws Exception {
        mvc.perform(get("/sample/gone"));
        assertThat(output).doesNotContain("Erro não tratado");
    }

    @Test
    void erroInesperadoNaoRevelaACausa() throws Exception {
        mvc.perform(get("/sample/bug"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("segredo"))));
    }

    @Test
    void logUsaOModeloDaRotaENaoOsValores(CapturedOutput output) throws Exception {
        mvc.perform(get("/sample/users/ana@exemplo.com?token=abc123"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"));

        assertThat(output).contains("/sample/users/{email}").doesNotContain("ana@exemplo.com", "abc123");
    }

    record SampleRequest(@NotBlank String name) {
    }

    @RestController
    static class SampleController {

        @GetMapping("/sample/rule")
        void rule() {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_EMPTY", "O módulo ainda tem lições.");
        }

        @GetMapping("/sample/gone")
        String gone() {
            throw new HttpMessageNotWritableException("Could not write JSON", new IOException("Broken pipe"));
        }

        @GetMapping("/sample/bug")
        void bug() {
            throw new IllegalStateException("segredo");
        }

        @GetMapping("/sample/users/{email}")
        void user(@PathVariable String email) {
        }

        @PostMapping("/sample")
        void create(@Valid @RequestBody SampleRequest request) {
        }
    }
}
