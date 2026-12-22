package br.com.clubebolinha.ranking;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Conquistas de série, calculadas na hora (sem tabela). Valem só para séries ENCERRADA de MD3 ou MD5 e vão para quem
 * tem linha no último jogo e estava no time vencedor dele (a mesma regra da série ganha). A data é a do último jogo.
 */
@Service
public class AchievementService {

    public static final String VARRIDA = "varrida";
    public static final String VIRADA = "virada-historica";
    public static final Map<String, String> TITLES = Map.of(VARRIDA, "Varrida", VIRADA, "Virada histórica");

    public record Hit(String key, long userId, long seriesId, String placar, Instant at) {
    }

    /** Total de uma conquista de todo o tempo e a data da última (count 0 e lastAt nulo se nunca ganhou). */
    public record Total(String key, String title, int count, Instant lastAt) {
    }

    private record Game(int number, String winner) {
    }

    private record Winner(long seriesId, int format, Instant at, String team, long userId) {
    }

    private final JdbcTemplate jdbc;

    AchievementService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Todas as conquistas do período (null = tudo), da mais nova para a mais antiga. */
    public List<Hit> hits(RankingService.Period p) {
        List<Winner> winners = jdbc.query("""
                SELECT s.id AS series_id, s.format, g.played_at, g.winner, gp.user_id
                FROM series s
                JOIN series_games g ON g.series_id = s.id
                  AND g.number = (SELECT MAX(g2.number) FROM series_games g2 WHERE g2.series_id = s.id)
                JOIN series_game_players gp ON gp.game_id = g.id
                JOIN series_players sp ON sp.series_id = s.id AND sp.user_id = gp.user_id
                WHERE s.status = 'ENCERRADA' AND s.format IN (3, 5) AND sp.team = g.winner"""
                        + RankingService.within(p, "g.played_at"),
                (rs, i) -> new Winner(rs.getLong("series_id"), rs.getInt("format"), RankingService.instant(rs, "played_at"),
                        rs.getString("winner"), rs.getLong("user_id")),
                RankingService.args(p));
        if (winners.isEmpty()) {
            return List.of();
        }
        Map<Long, List<Game>> games = new HashMap<>();
        jdbc.query("""
                SELECT g.series_id, g.number, g.winner FROM series_games g
                JOIN series s ON s.id = g.series_id
                WHERE s.status = 'ENCERRADA' AND s.format IN (3, 5)""",
                rs -> {
                    games.computeIfAbsent(rs.getLong("series_id"), k -> new ArrayList<>())
                            .add(new Game(rs.getInt("number"), rs.getString("winner")));
                });
        List<Hit> out = new ArrayList<>();
        for (Winner w : winners) {
            List<Game> gs = games.getOrDefault(w.seriesId(), List.of());
            int lost = (int) gs.stream().filter(g -> !g.winner().equals(w.team())).count();
            int won = gs.size() - lost;
            String placar = won + "–" + lost;
            if (lost == 0) {
                out.add(new Hit(VARRIDA, w.userId(), w.seriesId(), placar, w.at()));
            }
            boolean lostFirstTwo = gs.stream().filter(g -> g.number() <= 2).count() == 2
                    && gs.stream().filter(g -> g.number() <= 2).allMatch(g -> !g.winner().equals(w.team()));
            if (w.format() == 5 && lost == 2 && won == 3 && lostFirstTwo) {
                out.add(new Hit(VIRADA, w.userId(), w.seriesId(), placar, w.at()));
            }
        }
        out.sort(java.util.Comparator.comparing(Hit::at).reversed().thenComparing(Hit::seriesId, java.util.Comparator.reverseOrder()));
        return out;
    }

    /** As duas conquistas de um jogador, de todo o tempo (sempre as duas, mesmo com zero). */
    public List<Total> totals(long userId) {
        List<Hit> mine = hits(null).stream().filter(h -> h.userId() == userId).toList();
        List<Total> out = new ArrayList<>();
        for (String key : List.of(VARRIDA, VIRADA)) {
            List<Hit> ofKey = mine.stream().filter(h -> h.key().equals(key)).toList();
            out.add(new Total(key, TITLES.get(key), ofKey.size(), ofKey.isEmpty() ? null : ofKey.get(0).at()));
        }
        return out;
    }
}
