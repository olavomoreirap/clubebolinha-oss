-- Noite de Arena em rodadas: cada rodada é um sorteio novo (times de 2 ou 3) com a lista da noite naquele momento.
-- arena_players passa a ser só a lista da noite (quem está agora); os times ficam em arena_round_players.
CREATE TABLE arena_rounds (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    night_id  BIGINT NOT NULL REFERENCES arena_nights (id),
    number    INT    NOT NULL,
    drawn_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    skipped   BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT arena_rounds_unique UNIQUE (night_id, number)
);

-- team = número do time sorteado na rodada. Quem sai numa troca ganha left_at; quem entra herda o time.
CREATE TABLE arena_round_players (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    round_id  BIGINT NOT NULL REFERENCES arena_rounds (id),
    user_id   BIGINT NOT NULL REFERENCES users (id),
    team      INT    NOT NULL,
    joined_at TIMESTAMP WITH TIME ZONE NOT NULL,
    left_at   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT arena_round_players_unique UNIQUE (round_id, user_id)
);

INSERT INTO arena_rounds (night_id, number, drawn_at)
SELECT id, 1, created_at FROM arena_nights;

INSERT INTO arena_round_players (round_id, user_id, team, joined_at, left_at)
SELECT r.id, p.user_id, p.trio, p.joined_at, p.left_at
FROM arena_players p JOIN arena_rounds r ON r.night_id = p.night_id;

ALTER TABLE arena_matches ADD COLUMN round_id BIGINT REFERENCES arena_rounds (id);
UPDATE arena_matches SET round_id = (
    SELECT r.id FROM arena_rounds r WHERE r.night_id = arena_matches.night_id AND r.number = 1);

ALTER TABLE arena_players ALTER COLUMN trio DROP NOT NULL;
