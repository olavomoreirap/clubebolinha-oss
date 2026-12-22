-- Bloqueio por senha errada: sai da memória (o back dorme e pode ter mais de uma cópia).
CREATE TABLE login_attempts (
    username     VARCHAR(100) PRIMARY KEY,
    failures     INT NOT NULL,
    locked_until TIMESTAMP WITH TIME ZONE,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Linha usada como trava (SELECT ... FOR UPDATE) para um envio do programinha por vez entre cópias.
CREATE TABLE app_locks (
    name VARCHAR(30) PRIMARY KEY
);
INSERT INTO app_locks (name) VALUES ('ingest');

-- Uma partida por rodada de Arena, garantida pelo banco.
UPDATE arena_matches SET round_id = NULL
WHERE round_id IS NOT NULL
  AND id NOT IN (SELECT MIN(id) FROM arena_matches WHERE round_id IS NOT NULL GROUP BY round_id);
ALTER TABLE arena_matches ADD CONSTRAINT arena_matches_round_unique UNIQUE (round_id);
