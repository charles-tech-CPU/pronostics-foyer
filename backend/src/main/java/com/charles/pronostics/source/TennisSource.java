package com.charles.pronostics.source;

import com.charles.pronostics.domain.Sport;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * tennis-results : GET /tournaments puis GET /tournaments/{id}/matches. Les matchs n'y ont ni date ni heure : on
 * propose ceux dont les deux joueurs sont connus, dans les tournois en cours ou qui commencent dans la periode
 * (saison + semaine). Score = sets ; 3 sets gagnants en Grand Chelem (hors qualifications) et aux Next Gen
 * ATP Finals, 2 ailleurs. Les rencontres par equipes (Coupe Davis) et les poules ne sont pas proposees.
 */
@Component
public class TennisSource implements MatchSource {

    private static final Pattern SET = Pattern.compile("(\\d+)-(\\d+)");
    /** Abandon, forfait, disqualification : pas de score exact. */
    private static final Pattern UNFINISHED = Pattern.compile("ret|ab|w\\.?\\s?o|forfait|def|disq");

    private final RestClient http;

    @Autowired
    public TennisSource(@Value("${app.sources.tennis}") String url) {
        this(Http.client(url));
    }

    TennisSource(RestClient http) {
        this.http = http;
    }

    @Override
    public Sport sport() {
        return Sport.TENNIS;
    }

    @Override
    public List<SourceMatch> upcoming(LocalDate from, LocalDate to) {
        List<SourceMatch> out = new ArrayList<>();
        for (JsonNode t : Http.get(http, "/tournaments")) {
            if (inPeriod(t, from, to)) {
                for (JsonNode m :
                        Http.get(http, "/tournaments/{id}/matches", t.path("id").asLong())) {
                    if ("SCHEDULED".equals(Http.text(m, "status"))) {
                        SourceMatch match = toMatch(m, t);
                        if (match != null) {
                            out.add(match);
                        }
                    }
                }
            }
        }
        return out;
    }

    @Override
    public List<SourceMatch> refresh(Collection<Tracked> matches) {
        Set<Long> ids = matches.stream().map(Tracked::sourceId).collect(Collectors.toSet());
        List<SourceMatch> out = new ArrayList<>();
        for (Long tournament : matches.stream()
                .map(Tracked::sourceGroup)
                .filter(g -> g != null)
                .distinct()
                .toList()) {
            JsonNode t;
            try {
                t = Http.get(http, "/tournaments/{id}", tournament);
            } catch (HttpClientErrorException.NotFound e) {
                continue; // tournoi supprime : ses pronostics restent en attente
            }
            for (JsonNode m : Http.get(http, "/tournaments/{id}/matches", tournament)) {
                if (ids.contains(m.path("id").asLong())) {
                    SourceMatch match = toMatch(m, t);
                    if (match != null) {
                        out.add(match);
                    }
                }
            }
        }
        return out;
    }

    /** En cours, ou pas commence et prevu une semaine de la periode ; jamais termine ni en poules. */
    static boolean inPeriod(JsonNode t, LocalDate from, LocalDate to) {
        String status = Http.text(t, "status");
        if ("COMPLETED".equals(status) || t.path("roundRobin").asBoolean()) {
            return false;
        }
        if ("IN_PROGRESS".equals(status)) {
            return true;
        }
        Integer season = Http.integer(t, "season");
        Integer week = Http.integer(t, "weekNumber");
        if (season == null || week == null) {
            return false;
        }
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (d.get(IsoFields.WEEK_BASED_YEAR) == season && d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) == week) {
                return true;
            }
        }
        return false;
    }

    static int setsToWin(JsonNode t) {
        String category = Http.text(t, "category");
        boolean bestOfFive =
                ("GRAND_SLAM".equals(category) && !t.path("qualifying").asBoolean()) || "NEXT_GEN".equals(category);
        return bestOfFive ? 3 : 2;
    }

    static String player(JsonNode entry) {
        if (entry == null || entry.isNull() || entry.path("bye").asBoolean()) {
            return null;
        }
        String first = Http.text(entry, "playerFirstName");
        String last = Http.text(entry, "playerLastName");
        if (last == null) {
            return null;
        }
        return first == null ? last : first + " " + last;
    }

    /** Sets gagnes par chacun, d'apres le texte du score ("6-7(4) 7-6(2) 6-2" -> 2 et 1, vu du joueur 1). */
    static int[] sets(String score) {
        int[] won = new int[2];
        if (score == null) {
            return won;
        }
        Matcher m = SET.matcher(score);
        while (m.find()) {
            int a = Integer.parseInt(m.group(1));
            int b = Integer.parseInt(m.group(2));
            if (a != b) {
                won[a > b ? 0 : 1]++;
            }
        }
        return won;
    }

    static SourceMatch toMatch(JsonNode m, JsonNode t) {
        JsonNode entry1 = m.path("entry1");
        JsonNode entry2 = m.path("entry2");
        String side1 = player(entry1);
        String side2 = player(entry2);
        if (side1 == null || side2 == null) {
            return null;
        }
        int toWin = setsToWin(t);
        Long winnerEntry = Http.id(m, "winnerEntryId");
        boolean finished = "COMPLETED".equals(Http.text(m, "status")) && winnerEntry != null;
        Integer winner = null;
        Integer score1 = null;
        Integer score2 = null;
        boolean exact = false;
        if (finished) {
            winner = winnerEntry == entry1.path("id").asLong() ? 1 : 2;
            String text = String.valueOf(Http.text(m, "score")).toLowerCase(Locale.ROOT);
            int[] won = sets(text);
            // Le texte peut etre ecrit du cote du vainqueur : le vainqueur a le plus de sets
            int most = Math.max(won[0], won[1]);
            int least = Math.min(won[0], won[1]);
            score1 = winner == 1 ? most : least;
            score2 = winner == 1 ? least : most;
            exact = most == toWin && !UNFINISHED.matcher(text).find();
        }
        String name = String.valueOf(Http.text(t, "name"));
        return new SourceMatch(
                Sport.TENNIS,
                m.path("id").asLong(),
                t.path("id").asLong(),
                t.path("qualifying").asBoolean() ? name + " (qualifications)" : name,
                Http.text(m, "roundLabel"),
                side1,
                side2,
                null,
                toWin,
                finished,
                score1,
                score2,
                winner,
                exact);
    }
}
