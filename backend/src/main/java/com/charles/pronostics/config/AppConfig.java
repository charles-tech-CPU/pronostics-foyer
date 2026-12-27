package com.charles.pronostics.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class AppConfig {

    /** L'heure courante, remplacable dans les tests (verrouillage au coup d'envoi). */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
