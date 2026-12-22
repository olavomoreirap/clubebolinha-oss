-- Bode expiatório: no fim de uma série de Mayhem ou de uma partida de Arena, quem jogou vota em quem leva a culpa.
-- Uma votação por série ou por partida: as restrições de unicidade garantem isso mesmo com duas cópias do back.
CREATE TABLE bode_votacoes (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    series_id      BIGINT REFERENCES series (id) ON DELETE CASCADE,
    arena_match_id BIGINT REFERENCES arena_matches (id) ON DELETE CASCADE,
    losing_team    VARCHAR(1),
    opened_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    closes_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT bode_votacoes_alvo_check CHECK (
        (series_id IS NOT NULL AND arena_match_id IS NULL AND losing_team IS NOT NULL AND losing_team IN ('A', 'B'))
        OR (series_id IS NULL AND arena_match_id IS NOT NULL AND losing_team IS NULL)),
    CONSTRAINT bode_votacoes_serie_unique UNIQUE (series_id),
    CONSTRAINT bode_votacoes_partida_unique UNIQUE (arena_match_id)
);

CREATE TABLE bode_votos (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    votacao_id BIGINT NOT NULL REFERENCES bode_votacoes (id) ON DELETE CASCADE,
    voter_id   BIGINT NOT NULL REFERENCES users (id),
    voted_id   BIGINT NOT NULL REFERENCES users (id),
    CONSTRAINT bode_votos_unique UNIQUE (votacao_id, voter_id),
    CONSTRAINT bode_votos_proprio_check CHECK (voter_id <> voted_id)
);
