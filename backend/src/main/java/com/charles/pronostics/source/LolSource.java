package com.charles.pronostics.source;

import com.charles.pronostics.domain.Sport;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * lol-results : GET /matches?status=SCHEDULED&from= et GET /matches/{id}. Score = manches ; le format (BO1, BO3,
 * BO5) vient du match. Les BO2 (qui peuvent finir 1-1, saisons des annees 2010) ne sont pas proposes.
 */
@Component
public class LolSource implements MatchSource {

    /** Manches a gagner selon le format de la serie. */
    static final Map<String, Integer> TO_WIN = Map.of("BO1", 1, "BO3", 2, "BO5", 3);

    private final RestClient http;

    @Autowired
    public LolSource(@Value("${app.sources.lol}") String url) {
        this(Http.client(url));
    }

    LolSource(RestClient http) {
        this.http = http;
    }

    @Override
    public Sport sport() {
        return Sport.LOL;
    }

    @Override
    public List<SourceMatch> upcoming(LocalDate from, LocalDate to) {
        List<SourceMatch> out = new ArrayList<>();
        for (JsonNode m : Http.get(http, "/matches?status=SCHEDULED&from={f}", from)) {
            String date = Http.text(m, "date");
            if (date != null && !LocalDate.parse(date).isAfter(to)) {
                SourceMatch match = toMatch(m);
                if (match != null) {
                    out.add(match);
                }
            }
        }
        return out;
    }

    @Override
    public List<SourceMatch> refresh(Collection<Tracked> matches) {
        List<SourceMatch> out = new ArrayList<>();
        for (Tracked t : matches) {
            try {
                SourceMatch match = toMatch(Http.get(http, "/matches/{id}", t.sourceId()));
                if (match != null) {
                    out.add(match);
                }
            } catch (HttpClientErrorException.NotFound e) {
                // supprime dans lol-results : le pronostic reste en attente
            }
        }
        return out;
    }

    /** null pour un BO2, ou si une equipe manque encore. */
    static SourceMatch toMatch(JsonNode m) {
        Integer toWin = TO_WIN.get(Http.text(m, "bestOf"));
        String side1 = Http.text(m, "team1Name");
        String side2 = Http.text(m, "team2Name");
        if (toWin == null || side1 == null || side2 == null || Http.placeholder(side1) || Http.placeholder(side2)) {
            return null;
        }
        Integer score1 = Http.integer(m, "score1");
        Integer score2 = Http.integer(m, "score2");
        boolean finished = "COMPLETED".equals(Http.text(m, "status"))
                && score1 != null
                && score2 != null
                && !score1.equals(score2);
        String stage = Http.text(m, "stageName");
        String round = Http.text(m, "roundLabel");
        return new SourceMatch(
                Sport.LOL,
                m.path("id").asLong(),
                Http.id(m, "competitionId"),
                String.valueOf(Http.text(m, "competitionCode")),
                stage == null ? round : round == null ? stage : stage + " · " + round,
                side1,
                side2,
                Kickoff.of(Http.text(m, "date"), Http.text(m, "time")),
                toWin,
                finished,
                finished ? score1 : null,
                finished ? score2 : null,
                finished ? score1 > score2 ? 1 : 2 : null,
                finished && Math.max(score1, score2) == toWin);
    }
}
