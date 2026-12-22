-- Arena: cura e escudo em aliados (match-v5). Partidas antigas ficam com nulo.
ALTER TABLE arena_match_players ADD COLUMN heal_teammates INT;
ALTER TABLE arena_match_players ADD COLUMN shield_teammates INT;
