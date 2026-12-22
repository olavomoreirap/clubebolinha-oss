-- Build do jogador: só ids. items = um campo por slot (0 a 6) no formato "id:quantidade", vazio quando o slot não tem item
-- (ex.: 3124:1,3006:1,,,,,220013:2). champion_id = id do champion.json do Data Dragon. Jogos antigos ficam com NULL.
ALTER TABLE series_game_players ADD COLUMN champion_id VARCHAR(40);
ALTER TABLE series_game_players ADD COLUMN items VARCHAR(100);

-- Versão do Data Dragon vigente quando o jogo entrou (para montar a URL do ícone da época do jogo).
ALTER TABLE series_games ADD COLUMN ddragon_version VARCHAR(20);
