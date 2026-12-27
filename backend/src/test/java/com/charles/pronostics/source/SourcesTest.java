package com.charles.pronostics.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.charles.pronostics.domain.Outcome;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Lecture des reponses des trois applis, au format de leurs MatchDto. */
class SourcesTest {

    private final ObjectMapper json = new ObjectMapper();

    JsonNode read(String text) throws Exception {
        return json.readTree(text.replace('\'', '"'));
    }

    @Test
    void setsDuTennis() {
        assertThat(TennisSource.sets("6-7(4) 7-6(2) 6-2")).containsExactly(2, 1);
        assertThat(TennisSource.sets("4-6 2-6")).containsExactly(0, 2);
        assertThat(TennisSource.sets("6-7(2) 7-6(4) 10-7")).containsExactly(2, 1);
        assertThat(TennisSource.sets("w.o.")).containsExactly(0, 0);
    }

    @Test
    void matchDeTennis() throws Exception {
        JsonNode slam = read("{'id': 7, 'name': 'Open d Australie', 'category': 'GRAND_SLAM', 'qualifying': false}");
        JsonNode quali = read("{'id': 8, 'name': 'Open d Australie', 'category': 'GRAND_SLAM', 'qualifying': true}");
        assertThat(TennisSource.setsToWin(slam)).isEqualTo(3);
        assertThat(TennisSource.setsToWin(quali)).isEqualTo(2);

        JsonNode m = read("{'id': 5, 'roundLabel': '1er tour', 'status': 'COMPLETED', 'score': '6-4 3-6 6-2 6-1',"
                + " 'winnerEntryId': 2, 'entry1': {'id': 1, 'playerFirstName': 'Jannik', 'playerLastName': 'Sinner'},"
                + " 'entry2': {'id': 2, 'playerFirstName': 'Carlos', 'playerLastName': 'Alcaraz'}}");
        SourceMatch match = TennisSource.toMatch(m, slam);
        // Le score est ecrit du cote du vainqueur (joueur 2) : 3 sets a 1 pour lui
        assertThat(match.winner()).isEqualTo(2);
        assertThat(List.of(match.score1(), match.score2())).containsExactly(1, 3);
        assertThat(match.exactKnown()).isTrue();
        assertThat(match.side1()).isEqualTo("Jannik Sinner");

        JsonNode retired = read(
                "{'id': 6, 'status': 'COMPLETED', 'score': '6-4 2-1 ab.', 'winnerEntryId': 1,"
                        + " 'entry1': {'id': 1, 'playerLastName': 'Sinner'}, 'entry2': {'id': 2, 'playerLastName': 'Alcaraz'}}");
        assertThat(TennisSource.toMatch(retired, slam).exactKnown()).isFalse();
        JsonNode bye = read("{'id': 9, 'status': 'SCHEDULED', 'entry1': {'id': 1, 'playerLastName': 'Sinner'},"
                + " 'entry2': {'id': 2, 'bye': true}}");
        assertThat(TennisSource.toMatch(bye, slam)).isNull();
    }

    @Test
    void periodeDesTournois() throws Exception {
        LocalDate from = LocalDate.of(2026, 12, 28); // semaine 53 de 2026
        assertThat(TennisSource.inPeriod(read("{'status': 'IN_PROGRESS'}"), from, from.plusDays(7)))
                .isTrue();
        assertThat(TennisSource.inPeriod(
                        read("{'status': 'NOT_STARTED', 'season': 2027, 'weekNumber': 1}"), from, from.plusDays(7)))
                .isTrue();
        assertThat(TennisSource.inPeriod(
                        read("{'status': 'NOT_STARTED', 'season': 2027, 'weekNumber': 5}"), from, from.plusDays(7)))
                .isFalse();
        assertThat(TennisSource.inPeriod(read("{'status': 'COMPLETED'}"), from, from))
                .isFalse();
    }

    @Test
    void matchDeLol() throws Exception {
        JsonNode m = read("{'id': 3, 'competitionId': 4, 'competitionCode': 'LEC', 'stageName': 'Playoffs',"
                + " 'roundLabel': 'SF', 'date': '2026-03-01', 'time': '18:00:00', 'bestOf': 'BO5', 'team1Name': 'G2',"
                + " 'team2Name': 'Fnatic', 'score1': 3, 'score2': 1, 'status': 'COMPLETED'}");
        SourceMatch match = LolSource.toMatch(m);
        assertThat(match.toWin()).isEqualTo(3);
        assertThat(match.winner()).isEqualTo(1);
        assertThat(match.round()).isEqualTo("Playoffs · SF");
        assertThat(match.kickoff()).isEqualTo(Instant.parse("2026-03-01T17:00:00Z")); // heure de Paris
        assertThat(LolSource.toMatch(read("{'id': 1, 'bestOf': 'BO2', 'team1Name': 'A', 'team2Name': 'B'}")))
                .isNull();
    }

    @Test
    void matchDeFoot() throws Exception {
        JsonNode m = read("{'id': 11, 'competitionId': 2, 'competitionName': 'Ligue 1', 'competitionCountry': 'France',"
                + " 'date': '2026-08-15', 'time': null, 'team1Name': 'PSG', 'team2Name': 'OM', 'score1': 1,"
                + " 'score2': 1, 'status': 'COMPLETED'}");
        SourceMatch match = FootSource.toMatch(m);
        assertThat(match.competition()).isEqualTo("Ligue 1 (France)");
        assertThat(match.winner()).isZero();
        assertThat(match.kickoff()).isEqualTo(Instant.parse("2026-08-14T22:00:00Z"));
        assertThat(FootSource.toMatch(read("{'id': 12, 'team1Name': 'A DETERMINER (1)', 'team2Name': 'OM'}")))
                .isNull();
        assertThat(Outcome.grade(0, 0, 1, 1, match.winner(), true)).isEqualTo(Outcome.WINNER);
        assertThat(Outcome.grade(1, 1, 1, 1, 0, true)).isEqualTo(Outcome.EXACT);
        assertThat(Outcome.grade(2, 1, 1, 1, 0, true)).isEqualTo(Outcome.WRONG);
    }

    @Test
    void calendrierDuFootPagineEtBorne() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://foot/api");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://foot/api/matches/upcoming?page=0&size=200"))
                .andRespond(withSuccess("""
                        {"items": [
                          {"id": 1, "date": "2026-12-20", "status": "SCHEDULED", "team1Name": "A", "team2Name": "B"},
                          {"id": 2, "date": "2026-12-28", "time": "21:00:00", "status": "SCHEDULED", "team1Name": "C", "team2Name": "D"},
                          {"id": 3, "date": "2027-02-01", "status": "SCHEDULED", "team1Name": "E", "team2Name": "F"}
                        ], "totalCount": 3}
                        """, MediaType.APPLICATION_JSON));
        List<SourceMatch> upcoming =
                new FootSource(builder.build()).upcoming(LocalDate.of(2026, 12, 27), LocalDate.of(2027, 1, 3));
        assertThat(upcoming).extracting(SourceMatch::sourceId).containsExactly(2L);
        server.verify();
    }
}
