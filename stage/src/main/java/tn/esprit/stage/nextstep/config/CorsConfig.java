package tn.esprit.stage.nextstep.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

@Configuration
public class CorsConfig {

    @Bean
    public CorsFilter corsFilter() {

        CorsConfiguration config = new CorsConfiguration();

        // ✅ Autoriser Angular (port 4200)
        config.setAllowedOrigins(List.of(
                "http://localhost:4200"
        ));

        // ✅ Autoriser tous les headers
        config.setAllowedHeaders(List.of("*"));

        // ✅ Autoriser toutes les méthodes HTTP
        config.setAllowedMethods(List.of(
                "GET", "POST", "PUT",
                "DELETE", "OPTIONS", "PATCH"
        ));

        // ✅ Autoriser le token JWT
        config.setAllowCredentials(true);

        // ✅ Exposer le header Authorization
        config.setExposedHeaders(List.of(
                "Authorization", "Content-Type"
        ));

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        // ✅ Appliquer à toutes les URLs
        source.registerCorsConfiguration("/**", config);

        return new CorsFilter(source);
    }
}