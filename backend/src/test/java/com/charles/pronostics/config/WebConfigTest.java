package com.charles.pronostics.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

class WebConfigTest {

    private static final String[] DEFAULTS = {"http://*:5183", "http://*:8192", "https://*.ts.net:[*]"};

    /** Expose la configuration CORS enregistree (methode protegee de CorsRegistry). */
    private static final class InspectableCorsRegistry extends CorsRegistry {
        Map<String, CorsConfiguration> configurations() {
            return getCorsConfigurations();
        }
    }

    private static CorsConfiguration apiCors(String allowedOrigins) {
        InspectableCorsRegistry registry = new InspectableCorsRegistry();
        new WebConfig(allowedOrigins).addCorsMappings(registry);
        return registry.configurations().get("/api/**");
    }

    @Test
    void sansVariableLeFrontendViteEtTailscaleSontAutorises() {
        CorsConfiguration api = apiCors("");

        assertThat(api.getAllowedOriginPatterns()).containsExactly(DEFAULTS);
        assertThat(api.checkOrigin("http://localhost:5183")).isEqualTo("http://localhost:5183");
        assertThat(api.checkOrigin("http://192.168.1.20:5183")).isEqualTo("http://192.168.1.20:5183");
        assertThat(api.checkOrigin("http://autre-site.example")).isNull();
        assertThat(api.getAllowedMethods()).contains("GET", "POST", "PUT", "DELETE");
    }

    @Test
    void uneListeRemplaceLesMotifsParDefaut() {
        CorsConfiguration api = apiCors("http://*:8192, https://*:8292");

        assertThat(api.getAllowedOriginPatterns()).containsExactly("http://*:8192", "https://*:8292");
        assertThat(api.checkOrigin("http://localhost:8192")).isEqualTo("http://localhost:8192");
        assertThat(api.checkOrigin("http://localhost:5183")).isNull();
    }

    @Test
    void decoupageDeLaListe() {
        assertThat(WebConfig.parseOrigins(" http://*:8192 , ,https://*:8292, "))
                .containsExactly("http://*:8192", "https://*:8292");
        assertThat(WebConfig.parseOrigins(null)).containsExactly(DEFAULTS);
        assertThat(WebConfig.parseOrigins(" , ")).containsExactly(DEFAULTS);
    }
}
