package fr.kaplas.parkandsee;

import fr.kaplas.parkandsee.service.ProprietesSso;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Hachage des mots de passe (US16) et configuration du SSO OpenID Connect (US15, {@link ProprietesSso}). */
@Configuration
@EnableConfigurationProperties(ProprietesSso.class)
public class ConfigurationSecurite {

    /** Hachage des mots de passe : BCrypt, avec un sel propre à chaque mot de passe. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
