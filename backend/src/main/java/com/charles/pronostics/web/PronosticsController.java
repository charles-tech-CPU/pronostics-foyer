package com.charles.pronostics.web;

import com.charles.pronostics.domain.Outcome;
import com.charles.pronostics.domain.Sport;
import com.charles.pronostics.service.DashboardService;
import com.charles.pronostics.service.DashboardService.PlayerBoard;
import com.charles.pronostics.service.PlayerService;
import com.charles.pronostics.service.PlayerService.Player;
import com.charles.pronostics.service.PredictionService;
import com.charles.pronostics.service.PredictionService.Line;
import com.charles.pronostics.service.ScoringService;
import com.charles.pronostics.service.SyncService;
import com.charles.pronostics.service.SyncService.SourceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PronosticsController {

    public record NewPlayer(@NotBlank @Size(max = 30) String name) {}

    public record GuessIn(
            @NotNull @Min(0) @Max(30) Integer score1,
            @NotNull @Min(0) @Max(30) Integer score2) {}

    private final PlayerService players;
    private final PredictionService predictions;
    private final DashboardService dashboard;
    private final ScoringService scoring;
    private final SyncService sync;

    public PronosticsController(
            PlayerService players,
            PredictionService predictions,
            DashboardService dashboard,
            ScoringService scoring,
            SyncService sync) {
        this.players = players;
        this.predictions = predictions;
        this.dashboard = dashboard;
        this.scoring = scoring;
        this.sync = sync;
    }

    @GetMapping("/players")
    public List<Player> players() {
        return players.list();
    }

    @PostMapping("/players")
    @ResponseStatus(HttpStatus.CREATED)
    public Player createPlayer(@Valid @RequestBody NewPlayer body) {
        return players.create(body.name());
    }

    /** Matchs a pronostiquer (?sport=FOOT|TENNIS|LOL), avec le pronostic deja fait par ce profil. */
    @GetMapping("/players/{playerId}/open-matches")
    public List<Line> open(@PathVariable long playerId, @RequestParam(required = false) Sport sport) {
        return predictions.open(playerId, sport);
    }

    @GetMapping("/players/{playerId}/predictions")
    public List<Line> history(@PathVariable long playerId) {
        return predictions.history(playerId);
    }

    @PutMapping("/players/{playerId}/predictions/{matchId}")
    public Line predict(@PathVariable long playerId, @PathVariable long matchId, @Valid @RequestBody GuessIn body) {
        return predictions.predict(playerId, matchId, body.score1(), body.score2());
    }

    @DeleteMapping("/players/{playerId}/predictions/{matchId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable long playerId, @PathVariable long matchId) {
        predictions.cancel(playerId, matchId);
    }

    @GetMapping("/dashboard")
    public List<PlayerBoard> dashboard() {
        return dashboard.board();
    }

    @GetMapping("/scoring")
    public Map<String, Integer> scoring() {
        return scoring.points();
    }

    @PutMapping("/scoring")
    public Map<String, Integer> setScoring(@RequestBody Map<Outcome, Integer> body) {
        return scoring.update(body);
    }

    @GetMapping("/sync")
    public List<SourceStatus> syncStatus() {
        return sync.status();
    }

    /** Synchronise tout de suite (sinon toutes les 10 minutes). */
    @PostMapping("/sync")
    public List<SourceStatus> syncNow() {
        return sync.syncAll();
    }
}
