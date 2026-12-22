-- Uma chave do programinha por conta (gerar de novo substitui; revogar apaga). Só o hash SHA-256 fica guardado.
CREATE TABLE programinha_keys (
    user_id      BIGINT PRIMARY KEY REFERENCES users (id),
    key_hash     VARCHAR(64) NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    last_used_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT programinha_keys_hash_unique UNIQUE (key_hash)
);

-- Chave de envio por partida (UUID do programinha): o mesmo envio não duplica o jogo.
ALTER TABLE series_games ADD COLUMN submission_id VARCHAR(36);
ALTER TABLE series_games ADD CONSTRAINT series_games_submission_unique UNIQUE (submission_id);
