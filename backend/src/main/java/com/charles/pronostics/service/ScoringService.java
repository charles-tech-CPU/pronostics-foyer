package com.charles.pronostics.service;

import com.charles.pronostics.domain.Outcome;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Le bareme (table scoring_rule) : 0 pour un mauvais vainqueur, 1 pour le bon vainqueur, 3 pour le score exact
 * au depart. Les points se calculent a la lecture : un changement s'applique aussi aux pronostics passes.
 */
@Service
public class ScoringService {

    private final JdbcTemplate jdbc;

    public ScoringService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Integer> points() {
        Map<String, Integer> points = new LinkedHashMap<>();
        for (Outcome o : Outcome.values()) {
            points.put(o.name(), 0);
        }
        jdbc.query("SELECT outcome, points FROM scoring_rule", rs -> {
            points.put(rs.getString(1), rs.getInt(2));
        });
        return points;
    }

    @Transactional
    public Map<String, Integer> update(Map<Outcome, Integer> changes) {
        changes.forEach((outcome, value) -> {
            if (value == null || value < -100 || value > 100) {
                throw new IllegalArgumentException("Points entre -100 et 100.");
            }
            jdbc.update(
                    "INSERT INTO scoring_rule (outcome, points) VALUES (?, ?)"
                            + " ON CONFLICT (outcome) DO UPDATE SET points = EXCLUDED.points",
                    outcome.name(),
                    value);
        });
        return points();
    }
}
