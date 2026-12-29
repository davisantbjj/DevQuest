package br.com.devquest.identity;

import br.com.devquest.shared.error.ApiException;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Sessão em cookie, CSRF no modo SPA e regras por papel. Tudo o que não está liberado aqui exige login. */
@Configuration
@EnableMethodSecurity
@EnableAsync
@EnableScheduling
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contexts,
            CsrfTokenRepository csrfTokens, GoogleLogin google,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        google.configure(http);
        return http
                .authorizeHttpRequests(rules -> rules
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/actuator/health").permitAll()
                        .requestMatchers("/api/v1/auth/csrf", "/api/v1/auth/register", "/api/v1/auth/verify-email",
                                "/api/v1/auth/verification-emails", "/api/v1/auth/login", "/api/v1/auth/providers",
                                "/api/v1/auth/password-reset-requests", "/api/v1/auth/password-resets",
                                "/api/v1/auth/google", "/api/v1/auth/google/callback").permitAll()
                        // O catálogo é público, só para leitura.
                        .requestMatchers(HttpMethod.GET, "/api/v1/learning-areas", "/api/v1/learning-paths",
                                "/api/v1/learning-paths/*", "/api/v1/journeys", "/api/v1/journeys/*").permitAll()
                        // Barreira geral do painel; cada operação ainda restringe o próprio papel.
                        .requestMatchers("/api/v1/admin/**").hasAnyRole(
                                Role.CONTENT_EDITOR.name(), Role.CONTENT_REVIEWER.name(), Role.ADMIN.name())
                        .anyRequest().authenticated())
                .securityContext(context -> context.securityContextRepository(contexts))
                // Quem troca a sessão no login é Sessions.open. Se o Spring trocasse o código antes, a sessão antiga
                // continuaria no banco e seria reaproveitada.
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.none()))
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokens))
                // Os erros saem no mesmo formato do resto da API, pelo ApiExceptionHandler.
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, ex) -> errors.resolveException(
                                request, response, null, new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                                        "Entre para continuar.")))
                        .accessDeniedHandler((request, response, ex) -> errors.resolveException(
                                request, response, null, ex instanceof CsrfException
                                        ? new ApiException(HttpStatus.FORBIDDEN, "CSRF_INVALID",
                                                "Recarregue a página e tente de novo.")
                                        : ex)))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /** O JavaScript da tela precisa ler este cookie; ele não dá acesso a nada sem o cookie de sessão. */
    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax").path("/"));
        return repository;
    }
}
