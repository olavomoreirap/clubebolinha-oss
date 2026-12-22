-- Ícone e nível de invocador (summoner-v4), buscados ao vincular o Riot ID e atualizados no máximo 1x por dia.
ALTER TABLE profiles ADD COLUMN profile_icon_id INT;
ALTER TABLE profiles ADD COLUMN summoner_level INT;
ALTER TABLE profiles ADD COLUMN summoner_synced_at TIMESTAMP WITH TIME ZONE;
