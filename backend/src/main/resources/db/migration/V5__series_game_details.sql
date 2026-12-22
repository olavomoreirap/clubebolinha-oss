ALTER TABLE series_games ADD COLUMN duration_seconds INT;
ALTER TABLE series_games ADD COLUMN source VARCHAR(12) NOT NULL DEFAULT 'MANUAL';
ALTER TABLE series_games ADD COLUMN created_by BIGINT REFERENCES users (id);
ALTER TABLE series_games ADD CONSTRAINT series_games_source_check CHECK (source IN ('MANUAL', 'PROGRAMINHA'));

CREATE TABLE series_game_players (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    game_id  BIGINT      NOT NULL REFERENCES series_games (id),
    user_id  BIGINT      NOT NULL REFERENCES users (id),
    champion VARCHAR(40) NOT NULL,
    kills    INT         NOT NULL,
    deaths   INT         NOT NULL,
    assists  INT         NOT NULL,
    cs       INT,
    level    INT,
    CONSTRAINT series_game_players_unique UNIQUE (game_id, user_id)
);
