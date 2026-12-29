package br.com.devquest.identity;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("devquest")
record IdentityProperties(String webUrl, String mailFrom, Consents consents, Admin admin, Google google) {

    record Consents(String termsVersion, String privacyVersion) {

        List<Consent> current() {
            return List.of(
                    new Consent(ConsentDocument.TERMS, termsVersion),
                    new Consent(ConsentDocument.PRIVACY, privacyVersion));
        }
    }

    /** Os endereços só mudam nos testes, que usam um Google simulado. */
    record Google(String clientId, String clientSecret, String authorizationUri, String tokenUri, String jwkSetUri,
            String issuer) {

        boolean enabled() {
            return !clientId.isBlank() && !clientSecret.isBlank();
        }

        @Override
        public String toString() {
            return "Google[***]";
        }
    }

    /** Não vira texto em log: o {@code toString} de um record mostraria a senha. */
    record Admin(String email, String password) {

        @Override
        public String toString() {
            return "Admin[***]";
        }
    }
}
