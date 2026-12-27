package com.charles.pronostics.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.charles.pronostics.domain.Sport;
import com.charles.pronostics.source.FootSource;
import com.charles.pronostics.source.LolSource;
import com.charles.pronostics.source.SourceMatch;
import com.charles.pronostics.source.TennisSource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.client.ResourceAccessException;

/** L'application entiere sur un vrai PostgreSQL ; les trois applis de resultats et l'horloge sont simulees. */
@SpringBootTest(properties = "app.sync.enabled=false")
@AutoConfigureMockMvc
class PronosticsApiTest {

    private static final EmbeddedPostgres POSTGRES = startPostgres();
    private static final Instant NOW = Instant.parse("2026-12-27T10:00:00Z");
    private static final Instant KICKOFF = Instant.parse("2026-12-28T20:00:00Z");

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate jdbc;

    @MockBean
    FootSource foot;

    @MockBean
    LolSource lol;

    @MockBean
    TennisSource tennis;

    @MockBean
    Clock clock;

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
    }

    static SourceMatch open(Sport sport, long id, Long group, Instant kickoff, Integer toWin) {
        return new SourceMatch(
                sport, id, group, "Comp", "J1", "A" + id, "B" + id, kickoff, toWin, false, null, null, null, true);
    }

    static SourceMatch done(
            Sport sport, long id, Long group, Integer toWin, int s1, int s2, int winner, boolean exact) {
        return new SourceMatch(
                sport, id, group, "Comp", "J1", "A" + id, "B" + id, KICKOFF, toWin, true, s1, s2, winner, exact);
    }

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE prediction, match, player RESTART IDENTITY CASCADE");
        jdbc.execute(
                "UPDATE scoring_rule SET points = CASE outcome WHEN 'WRONG' THEN 0 WHEN 'WINNER' THEN 1 ELSE 3 END");
        when(clock.instant()).thenReturn(NOW);
        when(foot.sport()).thenReturn(Sport.FOOT);
        when(lol.sport()).thenReturn(Sport.LOL);
        when(tennis.sport()).thenReturn(Sport.TENNIS);
        when(foot.upcoming(any(), any())).thenReturn(List.of(open(Sport.FOOT, 10, 1L, KICKOFF, null)));
        when(lol.upcoming(any(), any())).thenReturn(List.of(open(Sport.LOL, 20, 2L, KICKOFF, 2)));
        when(tennis.upcoming(any(), any())).thenReturn(List.of(open(Sport.TENNIS, 30, 3L, null, 3)));
        when(foot.refresh(anyCollection())).thenReturn(List.of());
        when(lol.refresh(anyCollection())).thenReturn(List.of());
        when(tennis.refresh(anyCollection())).thenReturn(List.of(open(Sport.TENNIS, 30, 3L, null, 3)));
    }

    JsonNode call(int status, MockHttpServletRequestBuilder request, Object body) throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();
        String content = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(content).isEqualTo(status);
        return content.isEmpty() ? null : json.readTree(content);
    }

    long matchId(Sport sport) {
        return jdbc.queryForObject("SELECT id FROM match WHERE sport = ?", Long.class, sport.name());
    }

    @Test
    void pronostiquerPuisNoterEtTableauDeBord() throws Exception {
        long charles = call(201, post("/api/players"), Map.of("name", "Charles"))
                .path("id")
                .asLong();
        long caitlyn = call(201, post("/api/players"), Map.of("name", "Caitlyn"))
                .path("id")
                .asLong();
        call(409, post("/api/players"), Map.of("name", "charles"));

        JsonNode status = call(200, post("/api/sync"), null);
        assertThat(status.findValuesAsText("ok")).containsOnly("true");
        assertThat(call(200, get("/api/players/" + charles + "/open-matches"), null))
                .hasSize(3);
        assertThat(call(200, get("/api/players/" + charles + "/open-matches?sport=LOL"), null))
                .hasSize(1);

        long footId = matchId(Sport.FOOT);
        long lolId = matchId(Sport.LOL);
        long tennisId = matchId(Sport.TENNIS);
        String charlesPredictions = "/api/players/" + charles + "/predictions/";
        call(200, put(charlesPredictions + footId), Map.of("score1", 2, "score2", 1));
        call(400, put(charlesPredictions + lolId), Map.of("score1", 2, "score2", 2)); // BO3 : 2-0 ou 2-1
        call(400, put(charlesPredictions + lolId), Map.of("score1", 3, "score2", 0));
        call(200, put(charlesPredictions + lolId), Map.of("score1", 2, "score2", 1));
        call(400, put(charlesPredictions + tennisId), Map.of("score1", 2, "score2", 1)); // 3 sets gagnants
        call(200, put(charlesPredictions + tennisId), Map.of("score1", 3, "score2", 1));
        call(200, put("/api/players/" + caitlyn + "/predictions/" + tennisId), Map.of("score1", 0, "score2", 3));
        call(200, put("/api/players/" + caitlyn + "/predictions/" + footId), Map.of("score1", 1, "score2", 1));
        call(204, delete("/api/players/" + caitlyn + "/predictions/" + footId), null);

        JsonNode open = call(200, get("/api/players/" + charles + "/open-matches?sport=FOOT"), null);
        assertThat(open.get(0).path("prediction").path("score1").asInt()).isEqualTo(2);

        // Coup d'envoi passe : plus de pronostic sur le foot ni le LoL
        when(clock.instant()).thenReturn(KICKOFF.plusSeconds(60));
        call(409, put(charlesPredictions + footId), Map.of("score1", 0, "score2", 0));
        assertThat(call(200, get("/api/players/" + charles + "/open-matches"), null))
                .hasSize(1); // le tennis

        // Les resultats arrivent
        when(foot.refresh(anyCollection())).thenReturn(List.of(done(Sport.FOOT, 10, 1L, null, 2, 1, 1, true)));
        when(lol.refresh(anyCollection())).thenReturn(List.of(done(Sport.LOL, 20, 2L, 2, 2, 0, 1, true)));
        when(tennis.refresh(anyCollection())).thenReturn(List.of(done(Sport.TENNIS, 30, 3L, 3, 3, 1, 1, true)));
        call(200, post("/api/sync"), null);
        call(409, put(charlesPredictions + tennisId), Map.of("score1", 3, "score2", 0)); // joue

        JsonNode history = call(200, get("/api/players/" + charles + "/predictions"), null);
        assertThat(history.findValuesAsText("outcome")).containsExactlyInAnyOrder("EXACT", "WINNER", "EXACT");

        JsonNode board = call(200, get("/api/dashboard"), null);
        JsonNode first = board.get(0);
        assertThat(first.path("name").asText()).isEqualTo("Charles");
        assertThat(first.path("total").path("predictions").asInt()).isEqualTo(3);
        assertThat(first.path("total").path("good").asInt()).isEqualTo(3);
        assertThat(first.path("total").path("exact").asInt()).isEqualTo(2);
        assertThat(first.path("total").path("points").asInt()).isEqualTo(7);
        assertThat(first.path("sports").path("LOL").path("points").asInt()).isEqualTo(1);
        JsonNode second = board.get(1).path("total");
        assertThat(second.path("wrong").asInt()).isEqualTo(1);
        assertThat(second.path("points").asInt()).isZero();

        // Bareme modifie : vaut aussi pour les pronostics passes
        call(200, put("/api/scoring"), Map.of("EXACT", 5));
        assertThat(call(200, get("/api/dashboard"), null)
                        .get(0)
                        .path("total")
                        .path("points")
                        .asInt())
                .isEqualTo(11);
        call(400, put("/api/scoring"), Map.of("WINNER", 500));
    }

    @Test
    void uneSourceEnPanneNeBloquePasLesAutres() throws Exception {
        when(foot.upcoming(any(), any())).thenThrow(new ResourceAccessException("connexion refusee"));
        JsonNode status = call(200, post("/api/sync"), null);
        assertThat(status.get(0).path("sport").asText()).isEqualTo("FOOT");
        assertThat(status.get(0).path("ok").asBoolean()).isFalse();
        assertThat(status.get(1).path("ok").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM match", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void unMatchJoueNeRedevientPasOuvert() throws Exception {
        long charles = call(201, post("/api/players"), Map.of("name", "Charles"))
                .path("id")
                .asLong();
        call(200, post("/api/sync"), null);
        call(
                200,
                put("/api/players/" + charles + "/predictions/" + matchId(Sport.FOOT)),
                Map.of("score1", 0, "score2", 0));
        when(foot.refresh(anyCollection())).thenReturn(List.of(done(Sport.FOOT, 10, 1L, null, 1, 1, 0, true)));
        call(200, post("/api/sync"), null);
        when(foot.refresh(anyCollection())).thenReturn(List.of());
        call(200, post("/api/sync"), null); // la source le renvoie encore "a venir" : ignore
        assertThat(jdbc.queryForObject("SELECT status FROM match WHERE sport = 'FOOT'", String.class))
                .isEqualTo("FINISHED");
        // Nul annonce, nul 1-1 : bon resultat, score faux
        assertThat(jdbc.queryForObject("SELECT outcome FROM prediction", String.class))
                .isEqualTo("WINNER");
        call(404, get("/api/players/999/predictions"), null);
    }
}
