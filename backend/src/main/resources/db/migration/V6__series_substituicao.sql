ALTER TABLE series ALTER COLUMN status SET DATA TYPE VARCHAR(20);
ALTER TABLE series DROP CONSTRAINT series_status_check;
ALTER TABLE series ADD CONSTRAINT series_status_check
    CHECK (status IN ('ABERTA', 'ENCERRADA', 'ENCERRADA_ANTES', 'CANCELADA'));

ALTER TABLE series_players ADD COLUMN joined_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE series_players ADD COLUMN left_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE series_players ADD COLUMN joined_after_game INT;
ALTER TABLE series_players ADD COLUMN left_after_game INT;
UPDATE series_players SET joined_at = (SELECT created_at FROM series WHERE series.id = series_players.series_id);
ALTER TABLE series_players ALTER COLUMN joined_at SET NOT NULL;
