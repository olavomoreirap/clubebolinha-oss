CREATE TABLE series (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    format     INT         NOT NULL,
    status     VARCHAR(12) NOT NULL,
    creator_id BIGINT      NOT NULL REFERENCES users (id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    closed_at  TIMESTAMP WITH TIME ZONE,
    CONSTRAINT series_format_check CHECK (format IN (1, 3, 5)),
    CONSTRAINT series_status_check CHECK (status IN ('ABERTA', 'ENCERRADA', 'CANCELADA'))
);

CREATE TABLE series_players (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    series_id BIGINT  NOT NULL REFERENCES series (id),
    user_id   BIGINT  NOT NULL REFERENCES users (id),
    team      VARCHAR(1) NOT NULL,
    CONSTRAINT series_players_team_check CHECK (team IN ('A', 'B')),
    CONSTRAINT series_players_unique UNIQUE (series_id, user_id)
);

CREATE TABLE series_games (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    series_id BIGINT  NOT NULL REFERENCES series (id),
    number    INT     NOT NULL,
    winner    VARCHAR(1) NOT NULL,
    played_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT series_games_winner_check CHECK (winner IN ('A', 'B')),
    CONSTRAINT series_games_unique UNIQUE (series_id, number)
);
