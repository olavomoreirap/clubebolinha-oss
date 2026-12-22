-- Noite de Arena: trios sorteados e as partidas da Riot (match-v5, filas 1740/1750, gameMode CHERRY).
CREATE TABLE arena_nights (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    status          VARCHAR(12) NOT NULL,
    creator_id      BIGINT      NOT NULL REFERENCES users (id),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    closed_at       TIMESTAMP WITH TIME ZONE,
    last_fetched_at TIMESTAMP WITH TIME ZONE,
    last_fetch_note VARCHAR(300),
    CONSTRAINT arena_nights_status_check CHECK (status IN ('ABERTA', 'ENCERRADA', 'CANCELADA'))
);

-- trio = número do trio sorteado (1, 2, ...). Quem sai numa troca ganha left_at; quem entra herda o trio.
CREATE TABLE arena_players (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    night_id  BIGINT NOT NULL REFERENCES arena_nights (id),
    user_id   BIGINT NOT NULL REFERENCES users (id),
    trio      INT    NOT NULL,
    joined_at TIMESTAMP WITH TIME ZONE NOT NULL,
    left_at   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT arena_players_unique UNIQUE (night_id, user_id)
);

CREATE TABLE arena_matches (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    night_id         BIGINT      NOT NULL REFERENCES arena_nights (id),
    match_id         VARCHAR(40) NOT NULL,
    started_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    duration_seconds INT,
    queue_id         INT         NOT NULL,
    ddragon_version  VARCHAR(20),
    CONSTRAINT arena_matches_unique UNIQUE (night_id, match_id)
);

-- items = 7 ids separados por vírgula (item0..item6, vazio = slot sem item); augments = 6 ids (playerAugment1..6).
CREATE TABLE arena_match_players (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    match_id     BIGINT NOT NULL REFERENCES arena_matches (id),
    user_id      BIGINT NOT NULL REFERENCES users (id),
    subteam_id   INT,
    placement    INT,
    champion     VARCHAR(40) NOT NULL,
    kills        INT NOT NULL,
    deaths       INT NOT NULL,
    assists      INT NOT NULL,
    damage       INT,
    healing      INT,
    items        VARCHAR(60),
    augments     VARCHAR(40),
    CONSTRAINT arena_match_players_unique UNIQUE (match_id, user_id)
);
