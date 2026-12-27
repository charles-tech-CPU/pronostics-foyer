package com.charles.pronostics.service;

import com.charles.pronostics.domain.Outcome;
import com.charles.pronostics.domain.Sport;
import com.charles.pronostics.source.MatchSource;
import com.charles.pronostics.source.MatchSource.Tracked;
import com.charles.pronostics.source.SourceMatch;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Recopie les matchs des trois applis de resultats : ceux a venir (a pronostiquer) et le resultat de ceux deja
 * recopies, puis note les pronostics des matchs joues. Une source en panne n'empeche pas les deux autres.
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    /** Derniere synchronisation d'une source : quand, et l'erreur s'il y en a eu une. */
    public record SourceStatus(
            Sport sport, String label, Instant at, boolean ok, String error, int upcoming, int finished) {}

    private final List<MatchSource> sources;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final int horizonDays;
    private final Map<Sport, SourceStatus> status = new EnumMap<>(Sport.class);

    public SyncService(
            List<MatchSource> sources,
            JdbcTemplate jdbc,
            TransactionTemplate transaction,
            Clock clock,
            @Value("${app.sync.horizon-days:7}") int horizonDays) {
        this.sources = sources;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
        this.horizonDays = horizonDays;
    }

    public synchronized List<SourceStatus> syncAll() {
        for (MatchSource source : sources) {
            sync(source);
        }
        return status();
    }

    public synchronized List<SourceStatus> status() {
        return sources.stream()
                .map(s -> status.getOrDefault(
                        s.sport(), new SourceStatus(s.sport(), s.sport().label(), null, false, null, 0, 0)))
                .sorted((a, b) -> a.sport().compareTo(b.sport()))
                .toList();
    }

    /** Relit un seul match juste avant d'accepter un pronostic (tennis : pas d'horaire pour verrouiller). */
    public void refreshOne(Sport sport, long sourceId, Long sourceGroup) {
        sources.stream().filter(s -> s.sport() == sport).findFirst().ifPresent(source -> {
            List<SourceMatch> fresh = source.refresh(List.of(new Tracked(sourceId, sourceGroup)));
            transaction.executeWithoutResult(tx -> {
                fresh.forEach(this::upsert);
                grade();
            });
        });
    }

    private void sync(MatchSource source) {
        Sport sport = source.sport();
        LocalDate today = LocalDate.ofInstant(clock.instant(), java.time.ZoneId.of("Europe/Paris"));
        try {
            List<SourceMatch> upcoming = source.upcoming(today, today.plusDays(horizonDays));
            List<Tracked> open = jdbc.query(
                    "SELECT source_id, source_group FROM match WHERE sport = ? AND status = 'OPEN'",
                    (rs, i) -> new Tracked(rs.getLong(1), (Long) rs.getObject(2)),
                    sport.name());
            List<SourceMatch> refreshed = source.refresh(open);
            int finished =
                    (int) refreshed.stream().filter(SourceMatch::finished).count();
            transaction.executeWithoutResult(tx -> {
                upcoming.forEach(this::upsert);
                refreshed.forEach(this::upsert);
                grade();
            });
            status.put(
                    sport,
                    new SourceStatus(sport, sport.label(), clock.instant(), true, null, upcoming.size(), finished));
        } catch (RuntimeException e) {
            log.warn("Synchronisation {} en echec : {}", sport, e.getMessage());
            status.put(
                    sport,
                    new SourceStatus(
                            sport, sport.label(), clock.instant(), false, "Source injoignable ou en erreur", 0, 0));
        }
    }

    /** Ajoute le match ou met a jour son etat ; un match deja joue ne redevient jamais "a jouer". */
    void upsert(SourceMatch m) {
        jdbc.update(
                """
                INSERT INTO match (sport, source_id, source_group, competition, round, side1, side2, kickoff, to_win,
                    status, score1, score2, winner, exact_known, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (sport, source_id) DO UPDATE SET
                    source_group = EXCLUDED.source_group, competition = EXCLUDED.competition, round = EXCLUDED.round,
                    side1 = EXCLUDED.side1, side2 = EXCLUDED.side2, kickoff = EXCLUDED.kickoff,
                    to_win = EXCLUDED.to_win, status = EXCLUDED.status, score1 = EXCLUDED.score1,
                    score2 = EXCLUDED.score2, winner = EXCLUDED.winner, exact_known = EXCLUDED.exact_known,
                    updated_at = EXCLUDED.updated_at
                WHERE match.status = 'OPEN' OR EXCLUDED.status = 'FINISHED'
                """,
                m.sport().name(),
                m.sourceId(),
                m.sourceGroup(),
                m.competition(),
                m.round(),
                m.side1(),
                m.side2(),
                m.kickoff() == null ? null : Timestamp.from(m.kickoff()),
                m.toWin(),
                m.finished() ? "FINISHED" : "OPEN",
                m.score1(),
                m.score2(),
                m.winner(),
                m.exactKnown(),
                Timestamp.from(clock.instant()));
    }

    /** Note les pronostics des matchs joues (et renote si un score a ete corrige dans la source). */
    void grade() {
        record Row(
                long player, long match, int p1, int p2, int a1, int a2, int winner, boolean exact, String outcome) {}
        List<Row> rows = jdbc.query(
                """
                SELECT p.player_id, p.match_id, p.score1, p.score2, m.score1, m.score2, m.winner, m.exact_known, p.outcome
                FROM prediction p JOIN match m ON m.id = p.match_id WHERE m.status = 'FINISHED'
                """,
                (rs, i) -> new Row(
                        rs.getLong(1),
                        rs.getLong(2),
                        rs.getInt(3),
                        rs.getInt(4),
                        rs.getInt(5),
                        rs.getInt(6),
                        rs.getInt(7),
                        rs.getBoolean(8),
                        rs.getString(9)));
        for (Row r : rows) {
            Outcome outcome = Outcome.grade(r.p1(), r.p2(), r.a1(), r.a2(), r.winner(), r.exact());
            if (!outcome.name().equals(r.outcome())) {
                jdbc.update(
                        "UPDATE prediction SET outcome = ? WHERE player_id = ? AND match_id = ?",
                        outcome.name(),
                        r.player(),
                        r.match());
            }
        }
    }
}
