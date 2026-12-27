package com.charles.pronostics.source;

import com.charles.pronostics.domain.Sport;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * foot-results : GET /matches/upcoming (pagine, trie par date, matchs pas encore joues) et
 * GET /matches?competitionId= pour relire les resultats. Score = buts ; resultat 1/N/2.
 */
@Component
public class FootSource implements MatchSource {

    private static final int PAGE_SIZE = 200;
    private static final int MAX_PAGES = 60;

    private final RestClient http;

    @Autowired
    public FootSource(@Value("${app.sources.foot}") String url) {
        this(Http.client(url));
    }

    FootSource(RestClient http) {
        this.http = http;
    }

    @Override
    public Sport sport() {
        return Sport.FOOT;
    }

    @Override
    public List<SourceMatch> upcoming(LocalDate from, LocalDate to) {
        List<SourceMatch> out = new ArrayList<>();
        for (int page = 0; page < MAX_PAGES; page++) {
            JsonNode items = Http.get(http, "/matches/upcoming?page={p}&size={s}", page, PAGE_SIZE)
                    .path("items");
            for (JsonNode m : items) {
                String date = Http.text(m, "date");
                if (date == null || LocalDate.parse(date).isAfter(to)) {
                    return out; // trie par date, les matchs sans date en dernier : fini
                }
                if (!LocalDate.parse(date).isBefore(from) && "SCHEDULED".equals(Http.text(m, "status"))) {
                    SourceMatch match = toMatch(m);
                    if (match != null) {
                        out.add(match);
                    }
                }
            }
            if (items.size() < PAGE_SIZE) {
                return out;
            }
        }
        return out;
    }

    @Override
    public List<SourceMatch> refresh(Collection<Tracked> matches) {
        Map<Long, Set<Long>> byCompetition = matches.stream()
                .filter(t -> t.sourceGroup() != null)
                .collect(Collectors.groupingBy(
                        Tracked::sourceGroup,
                        Collectors.mapping(Tracked::sourceId, Collectors.toCollection(HashSet::new))));
        List<SourceMatch> out = new ArrayList<>();
        byCompetition.forEach((competition, ids) -> {
            for (JsonNode m : Http.get(http, "/matches?competitionId={c}", competition)) {
                if (ids.contains(m.path("id").asLong())) {
                    SourceMatch match = toMatch(m);
                    if (match != null) {
                        out.add(match);
                    }
                }
            }
        });
        return out;
    }

    /** null si une equipe manque encore (tour pas encore tire). */
    static SourceMatch toMatch(JsonNode m) {
        String side1 = Http.text(m, "team1Name");
        String side2 = Http.text(m, "team2Name");
        if (side1 == null || side2 == null || Http.placeholder(side1) || Http.placeholder(side2)) {
            return null;
        }
        String status = Http.text(m, "status");
        Integer score1 = Http.integer(m, "score1");
        Integer score2 = Http.integer(m, "score2");
        boolean finished = ("COMPLETED".equals(status) || "FORFEIT".equals(status)) && score1 != null && score2 != null;
        String competition = Http.text(m, "competitionName");
        String country = Http.text(m, "competitionCountry");
        return new SourceMatch(
                Sport.FOOT,
                m.path("id").asLong(),
                Http.id(m, "competitionId"),
                country == null || competition == null || competition.contains(country)
                        ? String.valueOf(competition)
                        : competition + " (" + country + ")",
                Http.text(m, "roundLabel"),
                side1,
                side2,
                Kickoff.of(Http.text(m, "date"), Http.text(m, "time")),
                null,
                finished,
                finished ? score1 : null,
                finished ? score2 : null,
                finished ? Integer.compare(score1, score2) > 0 ? 1 : score1.equals(score2) ? 0 : 2 : null,
                !"FORFEIT".equals(status));
    }
}
