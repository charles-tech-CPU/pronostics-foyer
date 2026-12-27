package com.charles.pronostics.domain;

/** Resultat d'un pronostic une fois le match joue ; les points de chacun sont dans la table scoring_rule. */
public enum Outcome {
    /** Mauvais vainqueur (ou mauvais 1/N/2 au foot). */
    WRONG,
    /** Bon vainqueur, score faux. */
    WINNER,
    /** Score exact. */
    EXACT;

    /**
     * Note un pronostic (score1-score2 annonce) contre le resultat : winner 0 = nul, 1 ou 2 = ce cote ;
     * exactKnown faux (abandon, forfait) : le score exact ne peut pas etre atteint.
     */
    public static Outcome grade(
            int predicted1, int predicted2, int actual1, int actual2, int winner, boolean exactKnown) {
        int predictedWinner = Integer.compare(predicted1, predicted2) > 0 ? 1 : predicted1 == predicted2 ? 0 : 2;
        if (predictedWinner != winner) {
            return WRONG;
        }
        return exactKnown && predicted1 == actual1 && predicted2 == actual2 ? EXACT : WINNER;
    }
}
