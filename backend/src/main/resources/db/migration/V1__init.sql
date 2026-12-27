-- Pronostics du foyer : les profils, les matchs recopies depuis lol-results, foot-results et tennis-results,
-- les pronostics, et le bareme des points (modifiable depuis la page Reglages).

CREATE TABLE player (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(30) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX player_name_unique ON player (lower(name));

-- Un match d'une des trois applis de resultats, mis a jour a chaque synchronisation.
-- foot : score = buts ; tennis : sets ; LoL : manches. to_win : sets ou manches a gagner (NULL au foot).
CREATE TABLE match (
    id            BIGSERIAL PRIMARY KEY,
    sport         VARCHAR(10)  NOT NULL CHECK (sport IN ('FOOT', 'TENNIS', 'LOL')),
    source_id     BIGINT       NOT NULL,       -- id du match dans l'appli source
    source_group  BIGINT,                      -- competition (foot) ou tournoi (tennis) : pour relire les resultats
    competition   VARCHAR(200) NOT NULL,
    round         VARCHAR(120),
    side1         VARCHAR(200) NOT NULL,
    side2         VARCHAR(200) NOT NULL,
    kickoff       TIMESTAMPTZ,                 -- coup d'envoi ; NULL au tennis (l'appli n'a pas d'horaire)
    to_win        SMALLINT CHECK (to_win BETWEEN 1 AND 5),
    status        VARCHAR(10)  NOT NULL CHECK (status IN ('OPEN', 'FINISHED')),
    score1        SMALLINT,
    score2        SMALLINT,
    winner        SMALLINT CHECK (winner IN (0, 1, 2)),   -- 0 : match nul (foot)
    exact_known   BOOLEAN      NOT NULL DEFAULT TRUE,      -- FALSE : abandon, forfait (pas de score exact)
    updated_at    TIMESTAMPTZ  NOT NULL,
    UNIQUE (sport, source_id)
);
CREATE INDEX match_open ON match (status, kickoff);

-- Un pronostic : le score annonce (au tennis et au LoL, le vainqueur a to_win sets ou manches).
-- outcome : WRONG (mauvais vainqueur), WINNER (bon vainqueur, score faux), EXACT ; NULL tant que le match n'est pas joue.
CREATE TABLE prediction (
    player_id   BIGINT      NOT NULL REFERENCES player (id) ON DELETE CASCADE,
    match_id    BIGINT      NOT NULL REFERENCES match (id) ON DELETE CASCADE,
    score1      SMALLINT    NOT NULL CHECK (score1 BETWEEN 0 AND 30),
    score2      SMALLINT    NOT NULL CHECK (score2 BETWEEN 0 AND 30),
    outcome     VARCHAR(10) CHECK (outcome IN ('WRONG', 'WINNER', 'EXACT')),
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (player_id, match_id)
);
CREATE INDEX prediction_match ON prediction (match_id);

-- Bareme : les points se calculent a la lecture, un changement vaut donc aussi pour les pronostics passes.
CREATE TABLE scoring_rule (
    outcome  VARCHAR(10) PRIMARY KEY CHECK (outcome IN ('WRONG', 'WINNER', 'EXACT')),
    points   INTEGER     NOT NULL CHECK (points BETWEEN -100 AND 100)
);
INSERT INTO scoring_rule (outcome, points) VALUES ('WRONG', 0), ('WINNER', 1), ('EXACT', 3);
