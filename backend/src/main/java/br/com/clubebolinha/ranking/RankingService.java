package br.com.clubebolinha.ranking;

import br.com.clubebolinha.profile.Profile;
import br.com.clubebolinha.profile.ProfileRepository;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.UserRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Ranking calculado na hora, direto das tabelas de séries e de Arena (sem tabela de ranking).
 * Só entra quem marcou "Aparecer no ranking". Empate nos prêmios: fica quem chegou primeiro ao valor.
 */
@Service
public class RankingService {

    static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final int MIN_GAMES_MEDIA = 5;
    private static final int MIN_SERIES_FREGUES = 3;

    public record Period(Instant from, Instant to) {
    }

    public record Row(Long userId, String name, Integer profileIconId, int games, int wins, double winPct, int seriesWon,
                      int kills, int deaths, int assists, double kda) {
    }

    public record ArenaRow(Long userId, String name, Integer profileIconId, int matches, double avgPlacement, int firsts,
                           int top3, int kills, int deaths, int assists, double kda, long avgDamage) {
    }

    public record Prize(String key, String title, String hint, String mode, Long userId, String name, Integer profileIconId,
                        double value, String unit, String detail) {
    }

    public record Achievement(String key, String title, Long userId, String name, Integer profileIconId, Long seriesId,
                              String placar, Instant at) {
    }

    public record Ranking(String period, List<Row> mayhem, List<ArenaRow> arena, List<Prize> prizes,
                          List<Achievement> achievements) {
    }

    private record Person(String name, Integer iconId) {
    }

    private record Line(long userId, long gameId, long seriesId, int number, String winner, String team, Instant at,
                        String champion, int kills, int deaths, int assists) {
        boolean won() { return winner.equals(team); }
    }

    private record ArenaLine(long userId, Instant at, long matchId, Integer placement, String champion, int kills,
                             int deaths, int assists, Integer damage, Integer healTeam, Integer shieldTeam) {
    }

    /** Abates do time inteiro num jogo (inclui quem não aparece no ranking) e o maior abate individual do time. */
    private record TeamKills(int total, int max) {
    }

    private record SeriesResult(long userId, boolean won, Instant at) {
    }

    private record Cand(long userId, double value, Instant at, String detail) {
    }

    private final JdbcTemplate jdbc;
    private final ProfileRepository profiles;
    private final UserRepository users;
    private final AchievementService achievementService;
    private final br.com.clubebolinha.bode.BodeService bode;

    RankingService(JdbcTemplate jdbc, ProfileRepository profiles, UserRepository users, AchievementService achievementService,
                   br.com.clubebolinha.bode.BodeService bode) {
        this.bode = bode;
        this.achievementService = achievementService;
        this.jdbc = jdbc;
        this.profiles = profiles;
        this.users = users;
    }

    /** Do dia 1 do mês de agora (em São Paulo) até o dia 1 do mês seguinte. */
    public static Period currentMonth(Instant now) {
        ZonedDateTime start = now.atZone(ZONE).withDayOfMonth(1).toLocalDate().atStartOfDay(ZONE);
        return new Period(start.toInstant(), start.plusMonths(1).toInstant());
    }

    public Ranking ranking(Period period) {
        Map<Long, Person> people = acceptedPeople();
        List<Line> everyLine = mayhemLines(period);
        List<Line> lines = everyLine.stream().filter(l -> people.containsKey(l.userId())).toList();
        List<ArenaLine> arena = arenaLines(period).stream().filter(l -> people.containsKey(l.userId())).toList();
        Map<Long, Integer> seriesWon = seriesWon(period);

        List<Row> mayhem = lines.stream().collect(Collectors.groupingBy(Line::userId)).entrySet().stream()
                .map(e -> mayhemRow(e.getKey(), people.get(e.getKey()), e.getValue(), seriesWon.getOrDefault(e.getKey(), 0)))
                .sorted(Comparator.comparingDouble(Row::winPct).reversed().thenComparing(Comparator.comparingInt(Row::games).reversed())
                        .thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<ArenaRow> arenaRows = arena.stream().collect(Collectors.groupingBy(ArenaLine::userId)).entrySet().stream()
                .map(e -> arenaRow(e.getKey(), people.get(e.getKey()), e.getValue()))
                .sorted(Comparator.comparingDouble(ArenaRow::avgPlacement)
                        .thenComparing(Comparator.comparingInt(ArenaRow::matches).reversed())
                        .thenComparing(ArenaRow::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<Prize> prizes = prizes(lines, teamKills(everyLine), arena, seriesResults(period), people);
        addBode(prizes, "bode-mayhem", "MAYHEM", "Mais vezes escolhido pela galera para levar a culpa em séries de Mayhem", period, people);
        addBode(prizes, "bode-arena", "ARENA", "Mais vezes escolhido pela galera para levar a culpa em partidas de Arena", period, people);
        return new Ranking(period == null ? "all" : "month", mayhem, arenaRows, prizes,
                achievements(period, people));
    }

    private List<Achievement> achievements(Period period, Map<Long, Person> people) {
        return achievementService.hits(period).stream().filter(h -> people.containsKey(h.userId())).map(h -> {
            Person who = people.get(h.userId());
            return new Achievement(h.key(), AchievementService.TITLES.get(h.key()), h.userId(), who.name(), who.iconId(),
                    h.seriesId(), h.placar(), h.at());
        }).toList();
    }

    // ---------- contas

    private Map<Long, Person> acceptedPeople() {
        List<Profile> ok = profiles.findAll().stream().filter(Profile::isShowInRanking).toList();
        Map<Long, AppUser> byId = users.findAllById(ok.stream().map(Profile::getUserId).toList()).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        Map<Long, Person> out = new HashMap<>();
        for (Profile p : ok) {
            AppUser u = byId.get(p.getUserId());
            if (u == null || !u.isEnabled()) continue;
            String nick = p.getNickname();
            out.put(p.getUserId(), new Person(nick != null && !nick.isBlank() ? nick : u.getUsername(), p.getProfileIconId()));
        }
        return out;
    }

    // ---------- consultas

    static Instant instant(java.sql.ResultSet rs, String col) throws java.sql.SQLException {
        return rs.getObject(col, OffsetDateTime.class).toInstant();
    }

    static String within(Period p, String column) {
        return p == null ? "" : " AND " + column + " >= ? AND " + column + " < ?";
    }

    static Object[] args(Period p) {
        return p == null ? new Object[0] : new Object[]{OffsetDateTime.ofInstant(p.from(), ZONE), OffsetDateTime.ofInstant(p.to(), ZONE)};
    }

    /** Uma linha por jogador por jogo jogado (quem saiu numa troca só tem os jogos que jogou). */
    private List<Line> mayhemLines(Period p) {
        return jdbc.query("""
                SELECT gp.user_id, g.id AS game_id, g.series_id, g.number, g.winner, g.played_at, sp.team,
                       gp.champion, gp.kills, gp.deaths, gp.assists
                FROM series_game_players gp
                JOIN series_games g ON g.id = gp.game_id
                JOIN series_players sp ON sp.series_id = g.series_id AND sp.user_id = gp.user_id
                WHERE 1 = 1""" + within(p, "g.played_at"),
                (rs, i) -> new Line(rs.getLong("user_id"), rs.getLong("game_id"), rs.getLong("series_id"), rs.getInt("number"),
                        rs.getString("winner"), rs.getString("team"), instant(rs, "played_at"), rs.getString("champion"),
                        rs.getInt("kills"), rs.getInt("deaths"), rs.getInt("assists")),
                args(p));
    }

    /** Série ganha: só ENCERRADA; conta para quem tem linha no último jogo e estava no time vencedor dele. */
    private Map<Long, Integer> seriesWon(Period p) {
        Map<Long, Integer> out = new HashMap<>();
        jdbc.query("""
                SELECT gp.user_id
                FROM series s
                JOIN series_games g ON g.series_id = s.id
                  AND g.number = (SELECT MAX(g2.number) FROM series_games g2 WHERE g2.series_id = s.id)
                JOIN series_game_players gp ON gp.game_id = g.id
                JOIN series_players sp ON sp.series_id = s.id AND sp.user_id = gp.user_id
                WHERE s.status = 'ENCERRADA' AND sp.team = g.winner""" + within(p, "g.played_at"),
                rs -> {
                    out.merge(rs.getLong("user_id"), 1, Integer::sum);
                },
                args(p));
        return out;
    }

    /** Série encerrada de MD3 ou MD5, uma linha por jogador do último jogo: ganhou ou perdeu (mesma regra do seriesWon). */
    private List<SeriesResult> seriesResults(Period p) {
        return jdbc.query("""
                SELECT gp.user_id, g.played_at, (sp.team = g.winner) AS won
                FROM series s
                JOIN series_games g ON g.series_id = s.id
                  AND g.number = (SELECT MAX(g2.number) FROM series_games g2 WHERE g2.series_id = s.id)
                JOIN series_game_players gp ON gp.game_id = g.id
                JOIN series_players sp ON sp.series_id = s.id AND sp.user_id = gp.user_id
                WHERE s.status = 'ENCERRADA' AND s.format IN (3, 5)""" + within(p, "g.played_at"),
                (rs, i) -> new SeriesResult(rs.getLong("user_id"), rs.getBoolean("won"), instant(rs, "played_at")),
                args(p));
    }

    private static Map<String, TeamKills> teamKills(List<Line> every) {
        Map<String, TeamKills> out = new HashMap<>();
        for (Line l : every) {
            out.merge(l.gameId() + l.team(), new TeamKills(l.kills(), l.kills()),
                    (a, b) -> new TeamKills(a.total() + b.total(), Math.max(a.max(), b.max())));
        }
        return out;
    }

    private List<ArenaLine> arenaLines(Period p) {
        return jdbc.query("""
                SELECT mp.user_id, m.id AS match_pk, m.started_at, mp.placement, mp.champion, mp.kills, mp.deaths,
                       mp.assists, mp.damage, mp.heal_teammates, mp.shield_teammates
                FROM arena_match_players mp
                JOIN arena_matches m ON m.id = mp.match_id
                WHERE 1 = 1""" + within(p, "m.started_at"),
                (rs, i) -> new ArenaLine(rs.getLong("user_id"), instant(rs, "started_at"), rs.getLong("match_pk"),
                        (Integer) rs.getObject("placement"), rs.getString("champion"), rs.getInt("kills"),
                        rs.getInt("deaths"), rs.getInt("assists"), (Integer) rs.getObject("damage"), (Integer) rs.getObject("heal_teammates"),
                        (Integer) rs.getObject("shield_teammates")),
                args(p));
    }

    // ---------- contas de cada aba

    static double kda(int k, int d, int a) {
        return (k + a) / (double) Math.max(1, d);
    }

    private Row mayhemRow(long userId, Person who, List<Line> ls, int seriesWon) {
        int games = ls.size();
        int wins = (int) ls.stream().filter(Line::won).count();
        int k = ls.stream().mapToInt(Line::kills).sum();
        int d = ls.stream().mapToInt(Line::deaths).sum();
        int a = ls.stream().mapToInt(Line::assists).sum();
        return new Row(userId, who.name(), who.iconId(), games, wins, 100.0 * wins / games, seriesWon, k, d, a, kda(k, d, a));
    }

    private ArenaRow arenaRow(long userId, Person who, List<ArenaLine> ls) {
        List<Integer> places = ls.stream().map(ArenaLine::placement).filter(java.util.Objects::nonNull).toList();
        double avgPlace = places.isEmpty() ? 0 : places.stream().mapToInt(Integer::intValue).average().orElse(0);
        int firsts = (int) places.stream().filter(x -> x == 1).count();
        int top3 = (int) places.stream().filter(x -> x <= 3).count();
        int k = ls.stream().mapToInt(ArenaLine::kills).sum();
        int d = ls.stream().mapToInt(ArenaLine::deaths).sum();
        int a = ls.stream().mapToInt(ArenaLine::assists).sum();
        long avgDamage = Math.round(ls.stream().map(ArenaLine::damage).filter(java.util.Objects::nonNull)
                .mapToInt(Integer::intValue).average().orElse(0));
        return new ArenaRow(userId, who.name(), who.iconId(), ls.size(), places.isEmpty() ? 0 : avgPlace, firsts, top3, k, d, a,
                kda(k, d, a), avgDamage);
    }

    // ---------- prêmios

    private List<Prize> prizes(List<Line> lines, Map<String, TeamKills> team, List<ArenaLine> arena,
                               List<SeriesResult> series, Map<Long, Person> people) {
        List<Prize> out = new ArrayList<>();

        // 1. mais mortes (soma no Mayhem); chegou primeiro = quem fechou o total mais cedo
        Map<Long, List<Line>> byUser = lines.stream().collect(Collectors.groupingBy(Line::userId));
        List<Cand> deaths = new ArrayList<>();
        byUser.forEach((u, ls) -> {
            int total = ls.stream().mapToInt(Line::deaths).sum();
            if (total > 0) deaths.add(new Cand(u, total, last(ls.stream().map(Line::at)), null));
        });
        add(out, "mais-mortes", "MAYHEM", "Sacola de pancada", "Mais mortes no Mayhem", "mortes", best(deaths, true), people);

        // 2. maior KDA numa partida
        List<Cand> bestKda = new ArrayList<>();
        byUser.forEach((u, ls) -> ls.stream().max(Comparator.comparingDouble((Line l) -> kda(l.kills(), l.deaths(), l.assists()))
                .thenComparing(Line::at, Comparator.reverseOrder())).ifPresent(l -> {
            double v = kda(l.kills(), l.deaths(), l.assists());
            if (v > 0) bestKda.add(new Cand(u, v, l.at(), l.champion() + " " + l.kills() + "/" + l.deaths() + "/" + l.assists()));
        }));
        add(out, "maior-kda", "MAYHEM", "Intocável", "Maior KDA numa partida", "KDA", best(bestKda, true), people);

        // 3. maior sequência de derrotas
        List<Cand> streaks = new ArrayList<>();
        byUser.forEach((u, ls) -> {
            List<Line> sorted = ls.stream().sorted(Comparator.comparing(Line::at).thenComparingLong(Line::gameId)).toList();
            int run = 0, max = 0;
            Instant at = null;
            for (Line l : sorted) {
                run = l.won() ? 0 : run + 1;
                if (run > max) {
                    max = run;
                    at = l.at();
                }
            }
            if (max > 0) streaks.add(new Cand(u, max, at, null));
        });
        add(out, "maior-sequencia-derrotas", "MAYHEM", "Maré de azar", "Maior sequência de derrotas", "derrotas seguidas", best(streaks, true), people);

        // 4. mais 1º lugares na Arena
        Map<Long, List<ArenaLine>> arenaBy = arena.stream().collect(Collectors.groupingBy(ArenaLine::userId));
        List<Cand> firsts = new ArrayList<>();
        arenaBy.forEach((u, ls) -> {
            List<ArenaLine> wins = ls.stream().filter(l -> Integer.valueOf(1).equals(l.placement())).toList();
            if (!wins.isEmpty()) firsts.add(new Cand(u, wins.size(), last(wins.stream().map(ArenaLine::at)), null));
        });
        add(out, "mais-primeiros", "ARENA", "Rei da Arena", "Mais 1º lugares na Arena", "vezes em 1º", best(firsts, true), people);

        // 5. mais dano numa Arena
        List<Cand> damage = new ArrayList<>();
        arenaBy.forEach((u, ls) -> ls.stream().filter(l -> l.damage() != null)
                .max(Comparator.comparingInt(ArenaLine::damage).thenComparing(ArenaLine::at, Comparator.reverseOrder()))
                .ifPresent(l -> {
                    if (l.damage() > 0) damage.add(new Cand(u, l.damage(), l.at(), l.champion()));
                }));
        add(out, "mais-dano-arena", "ARENA", "Britadeira", "Mais dano numa partida de Arena", "de dano", best(damage, true), people);

        // 6. pé-frio: pior % de vitória com no mínimo 5 jogos de Mayhem
        List<Cand> cold = new ArrayList<>();
        byUser.forEach((u, ls) -> {
            if (ls.size() >= MIN_GAMES_MEDIA) {
                double pct = 100.0 * ls.stream().filter(Line::won).count() / ls.size();
                cold.add(new Cand(u, pct, last(ls.stream().map(Line::at)), ls.size() + " jogos"));
            }
        });
        add(out, "pe-frio", "MAYHEM", "Pé-frio", "Pior % de vitória (mínimo 5 jogos de Mayhem)", "% de vitória", best(cold, false), people);
        // ---- segunda leva

        // garçom: maior média de assistências por jogo
        List<Cand> waiter = new ArrayList<>();
        byUser.forEach((u, ls) -> {
            if (ls.size() >= MIN_GAMES_MEDIA) {
                double avg = ls.stream().mapToInt(Line::assists).average().orElse(0);
                if (avg > 0) waiter.add(new Cand(u, avg, last(ls.stream().map(Line::at)), ls.size() + " jogos"));
            }
        });
        add(out, "garcom", "MAYHEM", "Garçom", "Maior média de assistências por jogo (mínimo 5 jogos)", "assist./jogo", best(waiter, true), people);

        // carregador de piano: vitórias em que foi o maior abatedor do time (empate conta para todos)
        List<Cand> carry = new ArrayList<>();
        byUser.forEach((u, ls) -> {
            List<Line> carried = ls.stream().filter(l -> {
                TeamKills t = team.get(l.gameId() + l.team());
                return l.won() && t != null && t.total() > 0 && l.kills() == t.max();
            }).toList();
            if (!carried.isEmpty()) carry.add(new Cand(u, carried.size(), last(carried.stream().map(Line::at)), null));
        });
        add(out, "carregador-piano", "MAYHEM", "Carregador de piano", "Mais vitórias sendo quem mais abateu no time", "vitórias carregando", best(carry, true), people);

        // kamikaze: maior média de mortes por jogo
        List<Cand> kamikaze = new ArrayList<>();
        byUser.forEach((u, ls) -> {
            if (ls.size() >= MIN_GAMES_MEDIA) {
                double avg = ls.stream().mapToInt(Line::deaths).average().orElse(0);
                if (avg > 0) kamikaze.add(new Cand(u, avg, last(ls.stream().map(Line::at)), ls.size() + " jogos"));
            }
        });
        add(out, "kamikaze", "MAYHEM", "Kamikaze", "Maior média de mortes por jogo (mínimo 5 jogos)", "mortes/jogo", best(kamikaze, true), people);

        // turista: menor participação média nos abates do time (jogo sem abates no time fica fora)
        List<Cand> tourist = new ArrayList<>();
        byUser.forEach((u, ls) -> {
            if (ls.size() < MIN_GAMES_MEDIA) return;
            double avg = ls.stream().filter(l -> {
                TeamKills t = team.get(l.gameId() + l.team());
                return t != null && t.total() > 0;
            }).mapToDouble(l -> 100.0 * (l.kills() + l.assists()) / team.get(l.gameId() + l.team()).total())
                    .average().orElse(Double.NaN);
            if (!Double.isNaN(avg)) {
                tourist.add(new Cand(u, avg, last(ls.stream().map(Line::at)), Math.round(avg) + "% de participação"));
            }
        });
        add(out, "turista", "MAYHEM", "Turista", "Menor participação nos abates do time (mínimo 5 jogos)", "% de participação", best(tourist, false), people);

        // vice eterno: mais 2º lugares na Arena
        List<Cand> seconds = new ArrayList<>();
        arenaBy.forEach((u, ls) -> {
            List<ArenaLine> two = ls.stream().filter(l -> Integer.valueOf(2).equals(l.placement())).toList();
            if (!two.isEmpty()) seconds.add(new Cand(u, two.size(), last(two.stream().map(ArenaLine::at)), null));
        });
        add(out, "vice-eterno", "ARENA", "Vice eterno", "Mais 2º lugares na Arena", "vezes em 2º", best(seconds, true), people);

        // enfermeira do grupo: soma de cura + escudo em aliados (os dois nulos: partida fora; só um nulo vale 0)
        List<Cand> nurse = new ArrayList<>();
        arenaBy.forEach((u, ls) -> {
            List<ArenaLine> with = ls.stream().filter(l -> l.healTeam() != null || l.shieldTeam() != null).toList();
            long sum = with.stream().mapToLong(l -> (l.healTeam() == null ? 0 : l.healTeam())
                    + (l.shieldTeam() == null ? 0 : l.shieldTeam())).sum();
            if (sum > 0) nurse.add(new Cand(u, sum, last(with.stream().map(ArenaLine::at)), null));
        });
        add(out, "enfermeira", "ARENA", "Enfermeira do grupo", "Mais cura e escudo em aliados na Arena", "de cura e escudo", best(nurse, true), people);

        // freguês: mais séries MD3/MD5 perdidas (mínimo 3 séries); desempate: maior % perdida, quem chegou primeiro, menor id
        Map<Long, List<SeriesResult>> seriesBy = series.stream().filter(r -> people.containsKey(r.userId()))
                .collect(Collectors.groupingBy(SeriesResult::userId));
        record Fregues(long userId, int lost, int total, Instant at) {
        }
        List<Fregues> losers = new ArrayList<>();
        seriesBy.forEach((u, rs) -> {
            List<SeriesResult> lost = rs.stream().filter(r -> !r.won()).toList();
            if (rs.size() >= MIN_SERIES_FREGUES && !lost.isEmpty()) {
                losers.add(new Fregues(u, lost.size(), rs.size(), last(lost.stream().map(SeriesResult::at))));
            }
        });
        losers.stream().min(Comparator.comparingInt(Fregues::lost).reversed()
                .thenComparing(Comparator.comparingDouble((Fregues f) -> f.lost() / (double) f.total()).reversed())
                .thenComparing(Fregues::at).thenComparingLong(Fregues::userId)).ifPresent(f ->
                add(out, "fregues", "SERIES", "Freguês", "Mais séries perdidas (MD3 e MD5, mínimo 3 séries)", "séries perdidas",
                        Optional.of(new Cand(f.userId(), f.lost(), f.at(), "perdeu " + f.lost() + " de " + f.total())), people));
        return out;
    }

    /** Bode expiatório: mais vezes culpado nas votações encerradas; no empate, quem chegou primeiro ao total. */
    private void addBode(List<Prize> out, String key, String mode, String hint, Period p, Map<Long, Person> people) {
        Map<Long, List<Instant>> byUser = bode.culpas(mode, p == null ? null : p.from(), p == null ? null : p.to()).stream()
                .filter(c -> people.containsKey(c.userId()))
                .collect(Collectors.groupingBy(br.com.clubebolinha.bode.BodeService.Culpa::userId,
                        Collectors.mapping(br.com.clubebolinha.bode.BodeService.Culpa::at, Collectors.toList())));
        List<Cand> cands = byUser.entrySet().stream()
                .map(e -> new Cand(e.getKey(), e.getValue().size(), last(e.getValue().stream()), null)).toList();
        add(out, key, mode, "Bode expiatório", hint, "vezes culpado", best(cands, true), people);
    }

    private static Instant last(java.util.stream.Stream<Instant> s) {
        return s.max(Comparator.naturalOrder()).orElseThrow();
    }

    /** Maior (ou menor) valor; no empate, quem chegou primeiro; sobrou empate, o menor id. */
    private static Optional<Cand> best(List<Cand> cs, boolean highest) {
        Comparator<Cand> byValue = Comparator.comparingDouble(Cand::value);
        return cs.stream().min((highest ? byValue.reversed() : byValue)
                .thenComparing(Cand::at).thenComparingLong(Cand::userId));
    }

    private static void add(List<Prize> out, String key, String mode, String title, String hint, String unit, Optional<Cand> c,
                            Map<Long, Person> people) {
        c.ifPresent(x -> {
            Person p = people.get(x.userId());
            out.add(new Prize(key, title, hint, mode, x.userId(), p.name(), p.iconId(), x.value(), unit, x.detail()));
        });
    }
}
