package br.com.devquest.identity;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("devquest")
record IdentityProperties(String webUrl, String mailFrom, Consents consents, Admin admin) {

    record Consents(String termsVersion, String privacyVersion) {

        List<Consent> current() {
            return List.of(
                    new Consent(ConsentDocument.TERMS, termsVersion),
                    new Consent(ConsentDocument.PRIVACY, privacyVersion));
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
