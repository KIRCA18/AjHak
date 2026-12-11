package mk.ajhak.zdravje.web;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** CORS for /api/** from app.cors-origins (comma-separated; patterns such as https://*.onrender.com or * allowed). */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] origins;

    public CorsConfig(@Value("${app.cors-origins:http://localhost:5173}") String origins) {
        this.origins = Arrays.stream(origins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(origins.length == 0 ? new String[] {"*"} : origins)
                .allowedMethods("*")
                .allowedHeaders("*")
                .exposedHeaders("Content-Type", "Content-Disposition")
                .maxAge(3600);
    }
}
