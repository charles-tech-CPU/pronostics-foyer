package com.charles.pronostics.source;

import com.charles.pronostics.domain.Sport;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** Une appli de resultats (lol-results, foot-results, tennis-results), lue par son API, jamais modifiee. */
public interface MatchSource {

    Sport sport();

    /** Les matchs a jouer entre ces deux dates (incluses) : ceux qu'on peut pronostiquer. */
    List<SourceMatch> upcoming(LocalDate from, LocalDate to);

    /** L'etat actuel de ces matchs (pour lire les resultats) ; un match introuvable est simplement absent. */
    List<SourceMatch> refresh(Collection<Tracked> matches);

    /** Un match deja recopie : son id dans la source et son groupe (competition ou tournoi). */
    record Tracked(long sourceId, Long sourceGroup) {}
}
