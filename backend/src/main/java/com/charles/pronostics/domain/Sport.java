package com.charles.pronostics.domain;

/** Les trois sports pronostiques, chacun lu dans son appli de resultats. */
public enum Sport {
    FOOT("Foot"),
    TENNIS("Tennis"),
    LOL("LoL");

    private final String label;

    Sport(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
