package com.charles.pronostics.source;

import com.charles.pronostics.domain.Sport;
import java.time.Instant;

/**
 * Un match tel que l'appli source le donne, deja traduit : finished faux = a jouer. score1/score2 et winner
 * (0 = nul, 1 ou 2) ne comptent qu'une fois le match joue ; exactKnown faux pour un abandon ou un forfait.
 */
public record SourceMatch(
        Sport sport,
        long sourceId,
        Long sourceGroup,
        String competition,
        String round,
        String side1,
        String side2,
        Instant kickoff,
        Integer toWin,
        boolean finished,
        Integer score1,
        Integer score2,
        Integer winner,
        boolean exactKnown) {}
