package com.charles.pronostics.service;

import com.charles.pronostics.domain.Sport;
import jakarta.persistence.EntityNotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Les matchs a pronostiquer et les pronostics d'un profil. */
@Service
public class PredictionService {

    /** Score maximal annonce au foot. */
    static final int MAX_GOALS = 20;

    public record MatchView(
            long id,
            Sport sport,
            String competition,
            String round,
            String side1,
            String side2,
            Instant kickoff,
            Integer toWin,
            String status,
            boolean locked,
            Integer score1,
            Integer score2,
            Integer winner,
            boolean exactKnown) {}

    public record Guess(int score1, int score2) {}

    /** Un match, avec le pronostic du profil s'il en a fait un, son resultat et ses points. */
    public record Line(MatchView match, Guess prediction, String outcome, Integer points) {}

    private final JdbcTemplate jdbc;
    private final SyncService sync;
    private final ScoringService scoring;
    private final PlayerService players;
    private final Clock clock;

    public PredictionService(
            JdbcTemplate jdbc, SyncService sync, ScoringService scoring, PlayerService players, Clock clock) {
        this.jdbc = jdbc;
        this.sync = sync;
        this.scoring = scoring;
        this.players = players;
        this.clock = clock;
    }

    private static final String COLUMNS =
            "m.id, m.sport, m.competition, m.round, m.side1, m.side2, m.kickoff, m.to_win, m.status, m.score1,"
                    + " m.score2, m.winner, m.exact_known, p.score1 AS p1, p.score2 AS p2, p.outcome";

    private Line line(ResultSet rs, Map<String, Integer> points) throws SQLException {
        Timestamp kickoff = rs.getTimestamp("kickoff");
        Instant at = kickoff == null ? null : kickoff.toInstant();
        String status = rs.getString("status");
        boolean locked =
                !"OPEN".equals(status) || (at != null && !clock.instant().isBefore(at));
        MatchView match = new MatchView(
                rs.getLong("id"),
                Sport.valueOf(rs.getString("sport")),
                rs.getString("competition"),
                rs.getString("round"),
                rs.getString("side1"),
                rs.getString("side2"),
                at,
                (Integer) rs.getObject("to_win"),
                status,
                locked,
                (Integer) rs.getObject("score1"),
                (Integer) rs.getObject("score2"),
                (Integer) rs.getObject("winner"),
                rs.getBoolean("exact_known"));
        Integer p1 = (Integer) rs.getObject("p1");
        String outcome = rs.getString("outcome");
        return new Line(
                match,
                p1 == null ? null : new Guess(p1, rs.getInt("p2")),
                outcome,
                outcome == null ? null : points.get(outcome));
    }

    /** Les matchs encore ouverts aux pronostics (coup d'envoi pas encore passe), du plus proche au plus lointain. */
    public List<Line> open(long playerId, Sport sport) {
        players.require(playerId);
        Map<String, Integer> points = scoring.points();
        return jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM match m LEFT JOIN prediction p ON p.match_id = m.id AND p.player_id = ?"
                        + " WHERE m.status = 'OPEN' AND (m.kickoff IS NULL OR m.kickoff > ?)"
                        + " AND (?::text IS NULL OR m.sport = ?)"
                        + " ORDER BY m.kickoff NULLS LAST, m.competition, m.id",
                (rs, i) -> line(rs, points),
                playerId,
                Timestamp.from(clock.instant()),
                sport == null ? null : sport.name(),
                sport == null ? null : sport.name());
    }

    /** Tous les pronostics du profil, les plus recents d'abord (en attente, puis joues). */
    public List<Line> history(long playerId) {
        players.require(playerId);
        Map<String, Integer> points = scoring.points();
        return jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM prediction p JOIN match m ON m.id = p.match_id WHERE p.player_id = ?"
                        + " ORDER BY (p.outcome IS NULL) DESC, m.kickoff DESC NULLS FIRST, p.updated_at DESC",
                (rs, i) -> line(rs, points),
                playerId);
    }

    private record Target(Sport sport, long sourceId, Long sourceGroup) {}

    private Line find(long playerId, long matchId) {
        Map<String, Integer> points = scoring.points();
        return jdbc
                .query(
                        "SELECT " + COLUMNS
                                + " FROM match m LEFT JOIN prediction p ON p.match_id = m.id AND p.player_id = ?"
                                + " WHERE m.id = ?",
                        (rs, i) -> line(rs, points),
                        playerId,
                        matchId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Match introuvable : " + matchId));
    }

    /** Verifie que le match accepte encore les pronostics ; au tennis, relit d'abord la source (pas d'horaire). */
    private Line openMatch(long playerId, long matchId) {
        players.require(playerId);
        Line line = find(playerId, matchId);
        if (line.match().sport() == Sport.TENNIS && !line.match().locked()) {
            Target t = jdbc.queryForObject(
                    "SELECT sport, source_id, source_group FROM match WHERE id = ?",
                    (rs, i) -> new Target(Sport.valueOf(rs.getString(1)), rs.getLong(2), (Long) rs.getObject(3)),
                    matchId);
            try {
                sync.refreshOne(t.sport(), t.sourceId(), t.sourceGroup());
                line = find(playerId, matchId);
            } catch (RuntimeException e) {
                // tennis-results injoignable : on s'en tient au dernier etat connu
            }
        }
        if (line.match().locked()) {
            throw new ConflictException("Trop tard : ce match a commencé ou est déjà joué.");
        }
        return line;
    }

    // Sans transaction : au tennis, openMatch interroge la source (pas d'appel HTTP dans une transaction)
    public Line predict(long playerId, long matchId, int score1, int score2) {
        Line line = openMatch(playerId, matchId);
        validate(line.match(), score1, score2);
        Timestamp now = Timestamp.from(clock.instant());
        jdbc.update("""
                INSERT INTO prediction (player_id, match_id, score1, score2, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (player_id, match_id) DO UPDATE SET score1 = EXCLUDED.score1, score2 = EXCLUDED.score2,
                    updated_at = EXCLUDED.updated_at
                """, playerId, matchId, score1, score2, now, now);
        return find(playerId, matchId);
    }

    public void cancel(long playerId, long matchId) {
        openMatch(playerId, matchId);
        jdbc.update("DELETE FROM prediction WHERE player_id = ? AND match_id = ?", playerId, matchId);
    }

    /** Foot : un score quelconque. Tennis et LoL : un vainqueur avec to_win sets ou manches, l'autre moins. */
    static void validate(MatchView match, int score1, int score2) {
        if (score1 < 0 || score2 < 0) {
            throw new IllegalArgumentException("Un score ne peut pas être négatif.");
        }
        if (match.toWin() == null) {
            if (score1 > MAX_GOALS || score2 > MAX_GOALS) {
                throw new IllegalArgumentException("Score trop grand (" + MAX_GOALS + " buts au plus).");
            }
            return;
        }
        int toWin = match.toWin();
        int most = Math.max(score1, score2);
        int least = Math.min(score1, score2);
        if (most != toWin || least >= toWin) {
            String unit = match.sport() == Sport.TENNIS ? "sets" : "manches";
            throw new IllegalArgumentException(
                    "Le vainqueur gagne " + toWin + " " + unit + ", l'autre entre 0 et " + (toWin - 1) + ".");
        }
    }
}
