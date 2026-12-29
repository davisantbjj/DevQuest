package br.com.devquest.identity;

import br.com.devquest.identity.GoogleAccounts.GoogleUser;
import br.com.devquest.identity.GoogleAccounts.RefusedException;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenDecoderFactory;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.converter.ClaimTypeConverter;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Login com Google (OpenID Connect, com {@code state}, {@code nonce} e PKCE). O Spring Security conversa com o
 * Google e confere o que volta; daqui sai só a nossa sessão, e os tokens do Google são descartados.
 */
@Component
class GoogleLogin {

    static final String START = "/google";
    static final String CALLBACK = "/google/callback";

    private static final Logger log = LoggerFactory.getLogger(GoogleLogin.class);
    private static final String REGISTRATION = "google";
    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_KEYS_BYTES = 100_000;
    private static final Duration TIME_TO_ANSWER = Duration.ofMinutes(10);

    private final IdentityProperties properties;
    private final GoogleAccounts accounts;
    private final UserRepository users;
    private final Sessions sessions;

    GoogleLogin(IdentityProperties properties, GoogleAccounts accounts, UserRepository users, Sessions sessions) {
        this.properties = properties;
        this.accounts = accounts;
        this.users = users;
        this.sessions = sessions;
    }

    /** O Spring Security procura este bean para ler o id_token. O leitor é um só, para reaproveitar as chaves. */
    @Bean
    static JwtDecoderFactory<ClientRegistration> googleIdTokens() {
        Map<String, JwtDecoder> decoders = new ConcurrentHashMap<>();
        return registration -> decoders.computeIfAbsent(
                registration.getRegistrationId(), id -> idTokenDecoder(registration));
    }

    /** Tela de login com o motivo da falha em {@code erro}. */
    static URI failurePage(IdentityProperties properties, String reason) {
        return URI.create(properties.webUrl() + "/entrar?erro=" + reason);
    }

    void configure(HttpSecurity http) {
        if (!properties.google().enabled()) {
            return;
        }
        ClientRegistration registration = registration();
        var registrations = new InMemoryClientRegistrationRepository(registration);
        http.oauth2Login(login -> login
                .clientRegistrationRepository(registrations)
                .authorizedClientRepository(new DiscardedTokens())
                // Sem isto, o Spring criaria uma tela de login própria.
                .loginPage("/entrar")
                .authorizationEndpoint(endpoint -> endpoint
                        .authorizationRequestResolver(requests(registrations))
                        .authorizationRequestRepository(new ShortLivedRequests()))
                .redirectionEndpoint(endpoint -> endpoint.baseUri(AuthController.BASE + CALLBACK))
                .tokenEndpoint(endpoint -> endpoint.accessTokenResponseClient(tokenClient()))
                // O id_token já traz nome e e-mail: não precisa de outra consulta ao Google.
                .userInfoEndpoint(endpoint -> endpoint.oidcUserService(
                        request -> new DefaultOidcUser(List.of(), request.getIdToken())))
                .successHandler(this::finish)
                .failureHandler(this::fail));
    }

    private void finish(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        OidcUser google = (OidcUser) authentication.getPrincipal();
        try {
            User user = accounts.signIn(new GoogleUser(google.getSubject(), google.getEmail(),
                    Boolean.TRUE.equals(google.getEmailVerified()), google.getFullName()));
            sessions.open(user.id(), users.rolesOf(user.id()), request, response);
            response.sendRedirect(properties.webUrl() + "/inicio");
        } catch (RefusedException ex) {
            // O filtro do Spring já tinha posto a identidade do Google na sessão.
            sessions.close(request, response);
            response.sendRedirect(failurePage(properties, ex.getMessage()).toString());
        }
    }

    private void fail(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        String code = ex instanceof OAuth2AuthenticationException oauth ? oauth.getError().getErrorCode() : "";
        if (code.equals("access_denied")) {
            response.sendRedirect(failurePage(properties, "google-cancelado").toString());
            return;
        }
        // O código de erro pode vir do endereço, escrito por qualquer um: só entra no log se for simples.
        log.warn("Login com Google falhou: {}", code.matches("[a-z_]{1,60}") ? code : ex.getClass().getSimpleName());
        response.sendRedirect(failurePage(properties, "google-falhou").toString());
    }

    private ClientRegistration registration() {
        IdentityProperties.Google google = properties.google();
        return ClientRegistration.withRegistrationId(REGISTRATION)
                .clientId(google.clientId())
                .clientSecret(google.clientSecret())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                // Endereço fixo, igual ao cadastrado no Google: não depende do cabeçalho Host.
                .redirectUri(properties.webUrl() + AuthController.BASE + CALLBACK)
                .scope("openid", "email", "profile")
                .authorizationUri(google.authorizationUri())
                .tokenUri(google.tokenUri())
                .jwkSetUri(google.jwkSetUri())
                .issuerUri(google.issuer())
                .userNameAttributeName("sub")
                .build();
    }

    private static OAuth2AuthorizationRequestResolver requests(InMemoryClientRegistrationRepository registrations) {
        var resolver = new DefaultOAuth2AuthorizationRequestResolver(registrations, AuthController.BASE);
        resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce()
                .andThen(request -> request.additionalParameters(
                        // Em computador compartilhado, a pessoa confere com qual conta vai entrar.
                        parameters -> parameters.put("prompt", "select_account"))));
        return new OAuth2AuthorizationRequestResolver() {

            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
                return request.getRequestURI().equals(AuthController.BASE + START)
                        ? resolver.resolve(request, REGISTRATION)
                        : null;
            }

            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
                return resolver.resolve(request, registrationId);
            }
        };
    }

    private static RestClientAuthorizationCodeTokenResponseClient tokenClient() {
        var client = new RestClientAuthorizationCodeTokenResponseClient();
        var errors = new OAuth2ErrorResponseErrorHandler();
        client.setRestClient(RestClient.builder()
                .requestFactory(httpWithTimeouts())
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) ->
                        errors.handleError(request.getURI(), request.getMethod(), response))
                .build());
        return client;
    }

    /** Confere assinatura, emissor, destinatário e validade. O {@code nonce} é conferido pelo Spring. */
    private static JwtDecoder idTokenDecoder(ClientRegistration registration) {
        String keys = registration.getProviderDetails().getJwkSetUri();
        NimbusJwtDecoder decoder;
        try {
            decoder = NimbusJwtDecoder.withJwkSource(JWKSourceBuilder.create(URI.create(keys).toURL(),
                    new DefaultResourceRetriever(TIMEOUT_MS, TIMEOUT_MS, MAX_KEYS_BYTES)).build()).build();
        } catch (MalformedURLException ex) {
            throw new IllegalStateException(ex);
        }
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), new OidcIdTokenValidator(registration)));
        decoder.setClaimSetConverter(
                new ClaimTypeConverter(OidcIdTokenDecoderFactory.createDefaultClaimTypeConverters()));
        return decoder;
    }

    /** Sem limite de tempo, um Google fora do ar prenderia os pedidos. */
    private static SimpleClientHttpRequestFactory httpWithTimeouts() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(TIMEOUT_MS);
        factory.setReadTimeout(TIMEOUT_MS);
        return factory;
    }

    /** Guarda state, nonce e PKCE na sessão. A de um visitante dura só o tempo de ir ao Google e voltar. */
    private static class ShortLivedRequests implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

        private final HttpSessionOAuth2AuthorizationRequestRepository sessions =
                new HttpSessionOAuth2AuthorizationRequestRepository();

        @Override
        public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
            return sessions.loadAuthorizationRequest(request);
        }

        @Override
        public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorization, HttpServletRequest request,
                HttpServletResponse response) {
            sessions.saveAuthorizationRequest(authorization, request, response);
            HttpSession session = request.getSession(false);
            if (session != null && session.isNew()) {
                session.setMaxInactiveInterval((int) TIME_TO_ANSWER.toSeconds());
            }
        }

        @Override
        public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
                HttpServletResponse response) {
            return sessions.removeAuthorizationRequest(request, response);
        }
    }

    /** O DevQuest não acessa nada no Google em nome da pessoa: os tokens não são guardados. */
    private static class DiscardedTokens implements OAuth2AuthorizedClientRepository {

        @Override
        public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String registrationId,
                Authentication principal, HttpServletRequest request) {
            return null;
        }

        @Override
        public void saveAuthorizedClient(OAuth2AuthorizedClient client, Authentication principal,
                HttpServletRequest request, HttpServletResponse response) {
        }

        @Override
        public void removeAuthorizedClient(String registrationId, Authentication principal,
                HttpServletRequest request, HttpServletResponse response) {
        }
    }
}
