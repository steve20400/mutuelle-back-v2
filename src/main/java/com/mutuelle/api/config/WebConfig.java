package com.mutuelle.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.mutuelle.api.security.SecurityLevelInterceptor;

import java.util.Arrays;
import java.util.List;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** Origines autorisées (variable CORS_ALLOWED_ORIGINS, séparées par des virgules ; « * » = toutes). */
    private final List<String> allowedOrigins;

    /** Exige le code secret et le code de confirmation selon le niveau de l'opération (T11). */
    private final SecurityLevelInterceptor securityLevelInterceptor;

    public WebConfig(@Value("${app.cors.allowed-origins:*}") String allowedOrigins,
                     SecurityLevelInterceptor securityLevelInterceptor) {
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        this.securityLevelInterceptor = securityLevelInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Sur toutes les routes : le niveau exigé est déclaré sur la méthode, pas ici. Une
        // liste d'adresses tenue à cet endroit s'écarterait du code à la première route
        // ajoutée, ce que la tâche T11 supprime justement.
        registry.addInterceptor(securityLevelInterceptor);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping(Routes.API + "/**")
                .allowedOriginPatterns(allowedOrigins.toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(Routes.API + "/**", configuration);
        return source;
    }
}
