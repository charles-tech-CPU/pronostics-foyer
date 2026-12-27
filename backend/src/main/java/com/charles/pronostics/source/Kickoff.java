package com.charles.pronostics.source;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/** Coup d'envoi d'un match donne en date et heure locales (heure de Paris) ; sans heure, le debut de la journee. */
final class Kickoff {

    static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private Kickoff() {}

    static Instant of(String date, String time) {
        if (date == null) {
            return null;
        }
        LocalTime at = time == null ? LocalTime.MIDNIGHT : LocalTime.parse(time);
        return LocalDate.parse(date).atTime(at).atZone(PARIS).toInstant();
    }
}
