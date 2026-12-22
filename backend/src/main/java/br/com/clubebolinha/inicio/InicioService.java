package br.com.clubebolinha.inicio;

import br.com.clubebolinha.ranking.RankingService;
import br.com.clubebolinha.ranking.RankingService.Period;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Monta o painel /inicio. Os números do mês e o top 3 vêm do mesmo cálculo do ranking, sem regra duplicada. */
@Service
public class InicioService {

    static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    static final Duration PROGRAMINHA_SILENCE = Duration.ofDays(7);

    public record Programinha(boolean warn, String reason, Instant lastUsedAt, int gamesLast7Days) {
    }

    public record Member(Long userId, String name, Integer profileIconId, String champion) {
    }

    public record Team(String team, List<Member> members) {
    }

    public record SeriesNow(Long id, int format, int winsNeeded, int scoreA, int scoreB, int currentGame, String creator,
                            Instant createdAt, String myTeam, List<Team> teams, List<String> results) {
    }

    public record ArenaNow(Long id, String creator, Instant createdAt, int round, int players, Integer myTeam,
                           List<ArenaTeam> teams) {
    }

    public record ArenaTeam(int team, List<Member> members) {
    }

    public record Agora(List<SeriesNow> series, List<ArenaNow> arenas) {
    }

    public record MonthStats(int games, int wins, double winPct, int kills, int deaths, int assists, double kda) {
    }

    public record MeuMes(MonthStats atual, MonthStats anterior, List<Boolean> last5, Integer rankPos) {
    }

    public record Jogo(Instant at, String mode, String label, String champion, Boolean won, Integer placement, int kills,
                       int deaths, int assists, Long seriesId, Long nightId, Integer gameNumber, String matchId) {
    }

    public record Top3(List<RankingService.Row> mayhem, List<RankingService.ArenaRow> arena) {
    }

    public record ArenaUltima(Long id, Instant at, int rounds, int matches, List<String> bestNames, int bestFirsts) {
    }

    public record Inicio(String month, Programinha programinha, Agora agora, MeuMes meuMes, List<Jogo> ultimosJogos,
                         Top3 top3, List<RankingService.Prize> premios, ArenaUltima ultimaNoite,
                         List<br.com.clubebolinha.bode.BodeService.Pendente> votacoes) {
    }

    private record Line(Instant at, long seriesId, int number, boolean won, String champion, int k, int d, int a) {
    }

    private final JdbcTemplate jdbc;
    private final RankingService ranking;
    private final br.com.clubebolinha.bode.BodeService bode;

    InicioService(JdbcTemplate jdbc, RankingService ranking, br.com.clubebolinha.bode.BodeService bode) {
        this.bode = bode;
        this.jdbc = jdbc;
        this.ranking = ranking;
    }

    public Inicio inicio(String username, Instant now) {
        long me = jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
        Period month = RankingService.currentMonth(now);
        Period prev = new Period(month.from().atZone(ZONE).minusMonths(1).toInstant(), month.from());

        RankingService.Ranking rk = ranking.ranking(month);
        List<Line> mine = mayhemLines(me, null);
        List<Line> thisMonth = mine.stream().filter(l -> inside(l.at(), month)).toList();
        List<Line> lastMonth = mine.stream().filter(l -> inside(l.at(), prev)).toList();
        Integer pos = null;
        for (int i = 0; i < rk.mayhem().size(); i++) {
            if (rk.mayhem().get(i).userId() == me) {
                pos = i + 1;
            }
        }
        List<Boolean> last5 = thisMonth.stream().sorted(Comparator.comparing(Line::at).reversed()).limit(5)
                .map(Line::won).toList();
        MeuMes meuMes = new MeuMes(stats(thisMonth), stats(lastMonth), last5, pos);

        return new Inicio(month.from().atZone(ZONE).toLocalDate().toString().substring(0, 7),
                programinha(me, mine, now), agora(me), meuMes, ultimosJogos(me, mine),
                new Top3(rk.mayhem().stream().limit(3).toList(), rk.arena().stream().limit(3).toList()),
                premiosDoDia(rk.prizes(), now), ultimaNoite(), bode.pending(me));
    }

    // ---------- programinha

    private Programinha programinha(long me, List<Line> mine, Instant now) {
        List<Instant[]> key = jdbc.query("SELECT created_at, last_used_at FROM programinha_keys WHERE user_id = ?",
                (rs, i) -> new Instant[]{instant(rs, "created_at"), instant(rs, "last_used_at")}, me);
        Instant since = now.minus(PROGRAMINHA_SILENCE);
        int played = (int) mine.stream().filter(l -> l.at().isAfter(since)).count()
                + jdbc.queryForObject("""
                SELECT COUNT(*) FROM arena_match_players mp JOIN arena_matches m ON m.id = mp.match_id
                WHERE mp.user_id = ? AND m.started_at > ?""", Integer.class, me, OffsetDateTime.ofInstant(since, ZONE));
        if (key.isEmpty()) {
            return new Programinha(true, "SEM_CHAVE", null, played);
        }
        Instant last = key.get(0)[1];
        Instant reference = last != null ? last : key.get(0)[0];
        boolean silent = reference.isBefore(since);
        return new Programinha(silent && played > 0, silent && played > 0 ? "PARADA" : null, last, played);
    }

    // ---------- agora

    private Agora agora(long me) {
        List<SeriesNow> series = new ArrayList<>();
        var open = jdbc.queryForList("""
                SELECT s.id, s.format, s.created_at, COALESCE(NULLIF(pr.nickname, ''), u.username) AS creator
                FROM series s JOIN users u ON u.id = s.creator_id LEFT JOIN profiles pr ON pr.user_id = u.id
                WHERE s.status = 'ABERTA' ORDER BY s.created_at DESC""");
        for (var row : open) {
            long id = ((Number) row.get("id")).longValue();
            int format = ((Number) row.get("format")).intValue();
            List<String> results = jdbc.queryForList("SELECT winner FROM series_games WHERE series_id = ? ORDER BY number",
                    String.class, id);
            Map<Long, String> champs = new LinkedHashMap<>();
            jdbc.query("""
                    SELECT gp.user_id, gp.champion FROM series_game_players gp
                    JOIN series_games g ON g.id = gp.game_id
                    WHERE g.series_id = ? AND g.number = (SELECT MAX(number) FROM series_games WHERE series_id = ?)""",
                    rs -> {
                        champs.put(rs.getLong("user_id"), rs.getString("champion"));
                    }, id, id);
            Map<String, List<Member>> teams = new LinkedHashMap<>();
            teams.put("A", new ArrayList<>());
            teams.put("B", new ArrayList<>());
            String[] myTeam = {null};
            jdbc.query("""
                    SELECT sp.user_id, sp.team, COALESCE(NULLIF(pr.nickname, ''), u.username) AS name, pr.profile_icon_id
                    FROM series_players sp JOIN users u ON u.id = sp.user_id LEFT JOIN profiles pr ON pr.user_id = u.id
                    WHERE sp.series_id = ? AND sp.left_at IS NULL ORDER BY sp.joined_at, sp.id""", rs -> {
                long uid = rs.getLong("user_id");
                String team = rs.getString("team");
                teams.get(team).add(new Member(uid, rs.getString("name"), (Integer) rs.getObject("profile_icon_id"), champs.get(uid)));
                if (uid == me) {
                    myTeam[0] = team;
                }
            }, id);
            int a = (int) results.stream().filter("A"::equals).count();
            series.add(new SeriesNow(id, format, format / 2 + 1, a, results.size() - a, results.size() + 1,
                    (String) row.get("creator"), when(row.get("created_at")), myTeam[0],
                    teams.entrySet().stream().map(e -> new Team(e.getKey(), e.getValue())).toList(), results));
        }

        List<ArenaNow> arenas = new ArrayList<>();
        var nights = jdbc.queryForList("""
                SELECT n.id, n.created_at, COALESCE(NULLIF(pr.nickname, ''), u.username) AS creator
                FROM arena_nights n JOIN users u ON u.id = n.creator_id LEFT JOIN profiles pr ON pr.user_id = u.id
                WHERE n.status = 'ABERTA' ORDER BY n.created_at DESC""");
        for (var row : nights) {
            long id = ((Number) row.get("id")).longValue();
            Long roundId = null;
            int number = 0;
            var rounds = jdbc.queryForList("SELECT id, number FROM arena_rounds WHERE night_id = ? ORDER BY number DESC LIMIT 1", id);
            if (!rounds.isEmpty()) {
                roundId = ((Number) rounds.get(0).get("id")).longValue();
                number = ((Number) rounds.get(0).get("number")).intValue();
            }
            int players = jdbc.queryForObject("SELECT COUNT(*) FROM arena_players WHERE night_id = ? AND left_at IS NULL", Integer.class, id);
            Map<Integer, List<Member>> teams = new LinkedHashMap<>();
            Integer[] myTeam = {null};
            if (roundId != null) {
                jdbc.query("""
                        SELECT rp.user_id, rp.team, COALESCE(NULLIF(pr.nickname, ''), u.username) AS name, pr.profile_icon_id
                        FROM arena_round_players rp JOIN users u ON u.id = rp.user_id LEFT JOIN profiles pr ON pr.user_id = u.id
                        WHERE rp.round_id = ? AND rp.left_at IS NULL ORDER BY rp.team, rp.id""", rs -> {
                    long uid = rs.getLong("user_id");
                    int team = rs.getInt("team");
                    teams.computeIfAbsent(team, k -> new ArrayList<>())
                            .add(new Member(uid, rs.getString("name"), (Integer) rs.getObject("profile_icon_id"), null));
                    if (uid == me) {
                        myTeam[0] = team;
                    }
                }, roundId);
            }
            arenas.add(new ArenaNow(id, (String) row.get("creator"), when(row.get("created_at")),
                    number, players, myTeam[0],
                    teams.entrySet().stream().map(e -> new ArenaTeam(e.getKey(), e.getValue())).toList()));
        }
        return new Agora(series, arenas);
    }

    // ---------- meu mês e últimos jogos

    private List<Line> mayhemLines(long me, Period p) {
        return jdbc.query("""
                SELECT g.played_at, g.series_id, g.number, g.winner, sp.team, gp.champion, gp.kills, gp.deaths, gp.assists
                FROM series_game_players gp
                JOIN series_games g ON g.id = gp.game_id
                JOIN series_players sp ON sp.series_id = g.series_id AND sp.user_id = gp.user_id
                WHERE gp.user_id = ? ORDER BY g.played_at DESC""",
                (rs, i) -> new Line(instant(rs, "played_at"), rs.getLong("series_id"), rs.getInt("number"),
                        rs.getString("winner").equals(rs.getString("team")), rs.getString("champion"),
                        rs.getInt("kills"), rs.getInt("deaths"), rs.getInt("assists")), me);
    }

    private static boolean inside(Instant t, Period p) {
        return !t.isBefore(p.from()) && t.isBefore(p.to());
    }

    private static MonthStats stats(List<Line> ls) {
        int g = ls.size();
        int w = (int) ls.stream().filter(Line::won).count();
        int k = ls.stream().mapToInt(Line::k).sum();
        int d = ls.stream().mapToInt(Line::d).sum();
        int a = ls.stream().mapToInt(Line::a).sum();
        return new MonthStats(g, w, g == 0 ? 0 : 100.0 * w / g, k, d, a, (k + a) / (double) Math.max(1, d));
    }

    private List<Jogo> ultimosJogos(long me, List<Line> mine) {
        List<Jogo> all = new ArrayList<>();
        mine.stream().limit(5).forEach(l -> all.add(new Jogo(l.at(), "MAYHEM", "jogo " + l.number(), l.champion(),
                l.won(), null, l.k(), l.d(), l.a(), l.seriesId(), null, l.number(), null)));
        all.addAll(jdbc.query("""
                SELECT m.started_at, m.night_id, m.match_id, r.number AS round, mp.placement, mp.champion, mp.kills, mp.deaths, mp.assists
                FROM arena_match_players mp
                JOIN arena_matches m ON m.id = mp.match_id
                LEFT JOIN arena_rounds r ON r.id = m.round_id
                WHERE mp.user_id = ? ORDER BY m.started_at DESC LIMIT 5""",
                (rs, i) -> new Jogo(instant(rs, "started_at"), "ARENA", rs.getObject("round") == null ? "" : "rodada " + rs.getInt("round"),
                        rs.getString("champion"), null, (Integer) rs.getObject("placement"), rs.getInt("kills"),
                        rs.getInt("deaths"), rs.getInt("assists"), null, rs.getLong("night_id"),
                        null, rs.getString("match_id")), me));
        return all.stream().sorted(Comparator.comparing(Jogo::at).reversed()).limit(5).toList();
    }

    // ---------- prêmios e arena

    /** Dos prêmios do mês mostra 2, girando por dia do ano: o par muda sozinho a cada dia. */
    static List<RankingService.Prize> premiosDoDia(List<RankingService.Prize> all, Instant now) {
        if (all.size() <= 2) {
            return all;
        }
        int start = (now.atZone(ZONE).getDayOfYear() * 2) % all.size();
        return List.of(all.get(start), all.get((start + 1) % all.size()));
    }

    private ArenaUltima ultimaNoite() {
        var rows = jdbc.queryForList("""
                SELECT id, COALESCE(closed_at, created_at) AS at FROM arena_nights
                WHERE status = 'ENCERRADA' ORDER BY COALESCE(closed_at, created_at) DESC LIMIT 1""");
        if (rows.isEmpty()) {
            return null;
        }
        long id = ((Number) rows.get(0).get("id")).longValue();
        int rounds = jdbc.queryForObject("SELECT COUNT(*) FROM arena_rounds WHERE night_id = ? AND NOT skipped", Integer.class, id);
        int matches = jdbc.queryForObject("SELECT COUNT(*) FROM arena_matches WHERE night_id = ?", Integer.class, id);
        Map<String, Integer> firsts = new LinkedHashMap<>();
        jdbc.query("""
                SELECT COALESCE(NULLIF(pr.nickname, ''), u.username) AS name
                FROM arena_match_players mp JOIN arena_matches m ON m.id = mp.match_id
                JOIN users u ON u.id = mp.user_id LEFT JOIN profiles pr ON pr.user_id = u.id
                WHERE m.night_id = ? AND mp.placement = 1""", rs -> {
            firsts.merge(rs.getString("name"), 1, Integer::sum);
        }, id);
        int best = firsts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        List<String> names = firsts.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).sorted().collect(Collectors.toList());
        return new ArenaUltima(id, when(rows.get(0).get("at")), rounds, matches, names, best);
    }

    private static Instant instant(ResultSet rs, String col) throws SQLException {
        OffsetDateTime t = rs.getObject(col, OffsetDateTime.class);
        return t == null ? null : t.toInstant();
    }

    /** O driver devolve Timestamp ou OffsetDateTime conforme o banco; os dois viram Instant. */
    private static Instant when(Object v) {
        if (v instanceof java.sql.Timestamp t) {
            return t.toInstant();
        }
        return v instanceof OffsetDateTime o ? o.toInstant() : (Instant) v;
    }
}
