package br.com.devquest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/** O login é do módulo identity; sem a exclusão, o Spring criaria um usuário padrão com senha no log. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class DevQuestApplication {

    public static void main(String[] args) {
        SpringApplication.run(DevQuestApplication.class, args);
    }
}
