package com.charles.pronostics.service;

import com.charles.pronostics.domain.Sport;
import com.charles.pronostics.service.PlayerService.Player;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Tableau de bord : pour chaque profil, une colonne par sport et une colonne total. "17 pronostics, 15 bons,
 * 2 faux, dont 4 scores exacts" : les bons comptent les scores exacts.
 */
@Service
public class DashboardService {

    public record Tally(int predictions, int good, int wrong, int exact, int pending, int points) {
        static final Tally EMPTY = new Tally(0, 0, 0, 0, 0, 0);

        Tally plus(Tally o) {
            return new Tally(
                    predictions + o.predictions,
                    good + o.good,
                    wrong + o.wrong,
                    exact + o.exact,
                    pending + o.pending,
                    points + o.points);
        }
    }

    public record PlayerBoard(long playerId, String name, Map<String, Tally> sports, Tally total) {}

    private final JdbcTemplate jdbc;
    private final PlayerService players;
    private final ScoringService scoring;

    public DashboardService(JdbcTemplate jdbc, PlayerService players, ScoringService scoring) {
        this.jdbc = jdbc;
        this.players = players;
        this.scoring = scoring;
    }

    /** Les profils, du plus de points au moins. */
    public List<PlayerBoard> board() {
        Map<String, Integer> points = scoring.points();
        Map<Long, Map<String, Tally>> tallies = new LinkedHashMap<>();
        jdbc.query("""
                SELECT p.player_id, m.sport, p.outcome, count(*) FROM prediction p JOIN match m ON m.id = p.match_id
                GROUP BY p.player_id, m.sport, p.outcome
                """, rs -> {
            String outcome = rs.getString(3);
            int n = rs.getInt(4);
            Tally t = outcome == null
                    ? new Tally(0, 0, 0, 0, n, 0)
                    : new Tally(
                            n,
                            "WRONG".equals(outcome) ? 0 : n,
                            "WRONG".equals(outcome) ? n : 0,
                            "EXACT".equals(outcome) ? n : 0,
                            0,
                            n * points.getOrDefault(outcome, 0));
            tallies.computeIfAbsent(rs.getLong(1), k -> new LinkedHashMap<>()).merge(rs.getString(2), t, Tally::plus);
        });
        List<PlayerBoard> out = new ArrayList<>();
        for (Player p : players.list()) {
            Map<String, Tally> bySport = new LinkedHashMap<>();
            Tally total = Tally.EMPTY;
            for (Sport s : List.of(Sport.TENNIS, Sport.FOOT, Sport.LOL)) {
                Tally t = tallies.getOrDefault(p.id(), Map.of()).getOrDefault(s.name(), Tally.EMPTY);
                bySport.put(s.name(), t);
                total = total.plus(t);
            }
            out.add(new PlayerBoard(p.id(), p.name(), bySport, total));
        }
        out.sort((a, b) -> Integer.compare(b.total().points(), a.total().points()));
        return out;
    }
}
