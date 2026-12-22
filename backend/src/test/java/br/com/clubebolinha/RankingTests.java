package br.com.clubebolinha;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.clubebolinha.profile.Profile;
import br.com.clubebolinha.profile.ProfileRepository;
import br.com.clubebolinha.ranking.AchievementService;
import br.com.clubebolinha.ranking.RankingService;
import br.com.clubebolinha.series.SeriesGame;
import br.com.clubebolinha.series.SeriesService;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class RankingTests {

    @Autowired RankingService ranking;
    @Autowired AchievementService achievements;
    @Autowired SeriesService series;
    @Autowired UserRepository users;
    @Autowired ProfileRepository profiles;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    private Long user(String name, boolean accepts) {
        AppUser u = users.findByUsername(name)
                .orElseGet(() -> users.save(new AppUser(name, encoder.encode("x-senha-123"), Role.PLAYER, false)));
        Profile p = profiles.findById(u.getId()).orElseGet(() -> new Profile(u.getId()));
        p.linkRiot("puuid-" + name, name, "BR1");
        p.setShowInRanking(accepts);
        profiles.save(p);
        return u.getId();
    }

    private void win(String actor, Long seriesId, String winner) {
        var d = series.get(actor, seriesId);
        var lines = new ArrayList<SeriesService.PlayerLine>();
        for (var m : d.teamA()) lines.add(new SeriesService.PlayerLine(m.userId(), "Ashe", 5, 3, 7, null, null));
        for (var m : d.teamB()) lines.add(new SeriesService.PlayerLine(m.userId(), "Lux", 2, 6, 4, 120, 14));
        series.registerGame(seriesId, winner, 1500, SeriesGame.Source.MANUAL, null, lines);
    }

    @Test
    void contaPorJogoJogadoSerieGanhaComTrocaEQuemNaoAceitouFicaDeFora() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) ids.add(user("rk-" + i, i != 9)); // rk-9 não aceitou aparecer
        Long reserva = user("rk-res", true);
        Long id = series.create("rk-0", 3, ids).id();

        win("rk-0", id, "A");
        var antes = series.get("rk-0", id);
        var saiu = antes.teamB().stream().filter(m -> !m.userId().equals(ids.get(0)) && !m.userId().equals(ids.get(9))).findFirst().orElseThrow();
        series.substitute("rk-0", id, saiu.userId(), reserva);
        win("rk-0", id, "B");
        win("rk-0", id, "B"); // B fecha 2 a 1: o jogo decisivo é o 3

        var all = ranking.ranking(null);
        var depois = series.get("rk-0", id);
        var teamA = depois.teamA().stream().map(SeriesService.Member::userId).toList();
        var teamBNow = depois.teamB().stream().map(SeriesService.Member::userId).toList();

        // quem não aceitou não aparece, nem na tabela nem nos prêmios
        assertThat(all.mayhem()).extracting(RankingService.Row::userId).doesNotContain(ids.get(9));
        assertThat(all.prizes()).extracting(RankingService.Prize::userId).doesNotContain(ids.get(9));

        // time A: 3 jogos, 1 vitória, 15/9/21 -> KDA (15+21)/9 = 4,0, sem série ganha
        Long a = teamA.stream().filter(u -> !u.equals(ids.get(9))).findFirst().orElseThrow();
        var rowA = row(all, a);
        assertThat(rowA.games()).isEqualTo(3);
        assertThat(rowA.wins()).isEqualTo(1);
        assertThat(rowA.winPct()).isCloseTo(33.33, org.assertj.core.data.Offset.offset(0.01));
        assertThat(rowA.seriesWon()).isZero();
        assertThat(rowA.kda()).isEqualTo(4.0);

        // entrou na troca e estava no último jogo: 2 jogos, 2 vitórias e leva a série
        var rowRes = row(all, reserva);
        assertThat(rowRes.games()).isEqualTo(2);
        assertThat(rowRes.wins()).isEqualTo(2);
        assertThat(rowRes.winPct()).isEqualTo(100.0);
        assertThat(rowRes.seriesWon()).isEqualTo(1);
        assertThat(teamBNow).contains(reserva);

        // quem saiu só tem o jogo que jogou (perdeu) e não leva a série
        var rowSaiu = row(all, saiu.userId());
        assertThat(rowSaiu.games()).isEqualTo(1);
        assertThat(rowSaiu.wins()).isZero();
        assertThat(rowSaiu.seriesWon()).isZero();

        // no mês de agora (São Paulo) dá o mesmo; num período velho ninguém aparece
        assertThat(row(ranking.ranking(RankingService.currentMonth(Instant.now())), reserva).games()).isEqualTo(2);
        assertThat(ranking.ranking(new RankingService.Period(Instant.EPOCH, Instant.EPOCH.plusSeconds(60))).mayhem()).isEmpty();
        assertThat(all.prizes()).extracting(RankingService.Prize::key).contains("mais-mortes", "maior-kda", "maior-sequencia-derrotas");
        assertThat(ranking.ranking(RankingService.currentMonth(Instant.now())).prizes()).extracting(RankingService.Prize::key).doesNotContain("pe-frio"); // ninguém tem 5 jogos
    }

    @Test
    void mesUsaOFusoDeSaoPaulo() {
        // 01/03 02:00 UTC ainda é 28/02 23:00 em São Paulo: o mês é fevereiro
        var p = RankingService.currentMonth(Instant.parse("2026-03-01T02:00:00Z"));
        assertThat(p.from()).isEqualTo(Instant.parse("2026-02-01T03:00:00Z"));
        assertThat(p.to()).isEqualTo(Instant.parse("2026-03-01T03:00:00Z"));
    }

    @Test
    void arenaTemColocacaoMediaTop3EDano() {
        Long u = user("rk-arena", true);
        Long hidden = user("rk-arena-oculto", false);
        jdbc.update("INSERT INTO arena_nights (status, creator_id, created_at) VALUES ('ENCERRADA', ?, ?)", u, now());
        Long night = jdbc.queryForObject("SELECT MAX(id) FROM arena_nights", Long.class);
        match(night, "RK_1", u, hidden, 1, 1000);
        match(night, "RK_2", u, hidden, 3, 3000);
        var all = ranking.ranking(null);
        var r = all.arena().stream().filter(x -> x.userId().equals(u)).findFirst().orElseThrow();
        assertThat(r.matches()).isEqualTo(2);
        assertThat(r.avgPlacement()).isEqualTo(2.0);
        assertThat(r.firsts()).isEqualTo(1);
        assertThat(r.top3()).isEqualTo(2);
        assertThat(r.avgDamage()).isEqualTo(2000);
        assertThat(all.arena()).extracting(RankingService.ArenaRow::userId).doesNotContain(hidden);
        assertThat(all.prizes().stream().filter(p -> p.key().equals("mais-dano-arena")).findFirst().orElseThrow().value()).isEqualTo(3000.0);
    }

    // ---------- prêmios da segunda leva (cada teste usa um período só dele, de 2001 a 2007)

    private static RankingService.Period window(int year) {
        return new RankingService.Period(Instant.parse(year + "-03-01T03:00:00Z"), Instant.parse(year + "-04-01T03:00:00Z"));
    }

    private static OffsetDateTime at(int year, int day) {
        return OffsetDateTime.parse(year + "-03-" + String.format("%02d", day) + "T12:00:00Z");
    }

    private Long newSeries(int format, String status, int year, int day) {
        jdbc.update("INSERT INTO series (format, status, creator_id, created_at) VALUES (?, ?, (SELECT MIN(id) FROM users), ?)",
                format, status, at(year, day));
        return jdbc.queryForObject("SELECT MAX(id) FROM series", Long.class);
    }

    private void seat(Long seriesId, Long userId, String team, int year) {
        jdbc.update("INSERT INTO series_players (series_id, user_id, team, joined_at) VALUES (?, ?, ?, ?)", seriesId, userId, team, at(year, 1));
    }

    /** Cria o jogo e, para cada jogador {userId, kills, deaths, assists}, a linha de stats. */
    private void game(Long seriesId, int number, String winner, int year, int day, long[]... stats) {
        jdbc.update("INSERT INTO series_games (series_id, number, winner, played_at) VALUES (?, ?, ?, ?)", seriesId, number, winner, at(year, day));
        Long g = jdbc.queryForObject("SELECT MAX(id) FROM series_games", Long.class);
        for (long[] s : stats) {
            if (s.length == 0) continue;
            jdbc.update("INSERT INTO series_game_players (game_id, user_id, champion, kills, deaths, assists) VALUES (?, ?, 'Ashe', ?, ?, ?)",
                    g, s[0], s[1], s[2], s[3]);
        }
    }

    private RankingService.Prize prize(RankingService.Ranking r, String key) {
        return r.prizes().stream().filter(p -> p.key().equals(key)).findFirst().orElse(null);
    }

    @Test
    void garcomEKamikazeIgnoramQuemTemMenosDeCincoJogos() {
        int y = 2001;
        Long veterano = user("rk-g-vet", true);
        Long novato = user("rk-g-novo", true);
        Long id = newSeries(5, "ENCERRADA", y, 1);
        seat(id, veterano, "A", y);
        seat(id, novato, "B", y);
        for (int n = 1; n <= 5; n++) {
            game(id, n, "A", y, n, new long[]{veterano, 1, 6, 10}, n <= 4 ? new long[]{novato, 1, 9, 20} : new long[]{});
        }
        var r = ranking.ranking(window(y));
        var garcom = prize(r, "garcom");
        assertThat(garcom.userId()).isEqualTo(veterano);
        assertThat(garcom.value()).isEqualTo(10.0);
        assertThat(garcom.mode()).isEqualTo("MAYHEM");
        var kamikaze = prize(r, "kamikaze");
        assertThat(kamikaze.userId()).isEqualTo(veterano);
        assertThat(kamikaze.value()).isEqualTo(6.0);
    }

    @Test
    void carregadorDePianoContaEmpateDoMaiorEIgnoraDerrotaETimeSemAbates() {
        int y = 2002;
        Long p1 = user("rk-c-1", true);
        Long p2 = user("rk-c-2", true);
        Long oculto = user("rk-c-oculto", false);
        Long rival = user("rk-c-rival", true);
        Long id = newSeries(5, "ENCERRADA", y, 1);
        for (Long u : List.of(p1, p2, oculto)) seat(id, u, "A", y);
        seat(id, rival, "B", y);
        long[] r0 = {rival, 0, 0, 0};
        game(id, 1, "A", y, 1, new long[]{p1, 5, 0, 0}, new long[]{p2, 5, 0, 0}, new long[]{oculto, 1, 0, 0}, r0); // empate: os dois contam
        game(id, 2, "B", y, 2, new long[]{p1, 9, 0, 0}, new long[]{p2, 1, 0, 0}, new long[]{oculto, 0, 0, 0}, r0); // derrota: ninguém conta
        game(id, 3, "A", y, 3, new long[]{p1, 0, 0, 0}, new long[]{p2, 0, 0, 0}, new long[]{oculto, 0, 0, 0}, r0); // time com 0 abates: fora
        game(id, 4, "A", y, 4, new long[]{p1, 6, 0, 0}, new long[]{p2, 2, 0, 0}, new long[]{oculto, 1, 0, 0}, r0);
        game(id, 5, "A", y, 5, new long[]{p1, 3, 0, 0}, new long[]{p2, 1, 0, 0}, new long[]{oculto, 20, 0, 0}, r0); // o oculto é o maior do time
        var r = ranking.ranking(window(y));
        var piano = prize(r, "carregador-piano");
        assertThat(piano.userId()).isEqualTo(p1);
        assertThat(piano.value()).isEqualTo(2.0);
        assertThat(piano.mode()).isEqualTo("MAYHEM");
    }

    @Test
    void turistaIgnoraJogoSemAbatesNoTimeEQuemTemMenosDeCincoJogos() {
        int y = 2003;
        Long turista = user("rk-t-1", true);
        Long dono = user("rk-t-2", true);
        Long novo = user("rk-t-novo", true);
        Long rival = user("rk-t-rival", true);
        Long id = newSeries(5, "ENCERRADA", y, 1);
        seat(id, turista, "A", y);
        seat(id, dono, "A", y);
        seat(id, novo, "B", y);
        seat(id, rival, "B", y);
        for (int n = 1; n <= 5; n++) {
            game(id, n, "A", y, n, new long[]{turista, 1, 0, 0}, new long[]{dono, 9, 0, 1},
                    n <= 4 ? new long[]{novo, 0, 0, 0} : new long[]{}, n <= 4 ? new long[]{rival, 5, 0, 0} : new long[]{});
        }
        game(id, 6, "A", y, 6, new long[]{turista, 0, 0, 0}, new long[]{dono, 0, 0, 0}); // time A sem abates: fora da média
        var t = prize(ranking.ranking(window(y)), "turista");
        assertThat(t.userId()).isEqualTo(turista);
        assertThat(t.value()).isCloseTo(10.0, org.assertj.core.data.Offset.offset(0.001));
        assertThat(t.detail()).isEqualTo("10% de participação");
        assertThat(t.mode()).isEqualTo("MAYHEM");
    }

    private void arenaMatch(Long night, String matchId, int year, int day, Object[]... rows) {
        jdbc.update("INSERT INTO arena_matches (night_id, match_id, started_at, queue_id) VALUES (?, ?, ?, 1700)", night, matchId, at(year, day));
        Long m = jdbc.queryForObject("SELECT MAX(id) FROM arena_matches", Long.class);
        for (Object[] r : rows) { // {userId, placement, heal, shield}
            jdbc.update("INSERT INTO arena_match_players (match_id, user_id, placement, champion, kills, deaths, assists, damage, heal_teammates, shield_teammates) VALUES (?, ?, ?, 'Ashe', 1, 1, 1, 100, ?, ?)",
                    m, r[0], r[1], r[2], r[3]);
        }
    }

    private Long newNight() {
        jdbc.update("INSERT INTO arena_nights (status, creator_id, created_at) VALUES ('ENCERRADA', ?, ?)",
                jdbc.queryForObject("SELECT MIN(id) FROM users", Long.class), now());
        return jdbc.queryForObject("SELECT MAX(id) FROM arena_nights", Long.class);
    }

    @Test
    void viceEternoContaSoSegundoLugar() {
        int y = 2004;
        Long vice = user("rk-v-1", true);
        Long outro = user("rk-v-2", true);
        Long night = newNight();
        arenaMatch(night, "RKV_1", y, 1, new Object[]{vice, 2, null, null}, new Object[]{outro, 2, null, null});
        arenaMatch(night, "RKV_2", y, 2, new Object[]{vice, 2, null, null}, new Object[]{outro, 3, null, null});
        arenaMatch(night, "RKV_3", y, 3, new Object[]{vice, 1, null, null}, new Object[]{outro, 1, null, null});
        var p = prize(ranking.ranking(window(y)), "vice-eterno");
        assertThat(p.userId()).isEqualTo(vice);
        assertThat(p.value()).isEqualTo(2.0);
        assertThat(p.mode()).isEqualTo("ARENA");
    }

    @Test
    void enfermeiraSomaCuraEEscudoEIgnoraPartidaComOsDoisNulos() {
        int y = 2005;
        Long enf = user("rk-e-1", true);
        Long outra = user("rk-e-2", true);
        Long night = newNight();
        arenaMatch(night, "RKE_1", y, 1, new Object[]{enf, 5, 100, null}, new Object[]{outra, 5, null, null});
        arenaMatch(night, "RKE_2", y, 2, new Object[]{enf, 5, null, null}, new Object[]{outra, 5, 60, 30});
        arenaMatch(night, "RKE_3", y, 3, new Object[]{enf, 5, null, 50}, new Object[]{outra, 5, null, null});
        var r = ranking.ranking(window(y));
        var p = prize(r, "enfermeira");
        assertThat(p.userId()).isEqualTo(enf);
        assertThat(p.value()).isEqualTo(150.0);
        assertThat(p.mode()).isEqualTo("ARENA");

        // sem nenhuma partida com os campos, o prêmio nem aparece
        assertThat(prize(ranking.ranking(window(2006)), "enfermeira")).isNull();
    }

    @Test
    void freguesSoContaMd3Md5EncerradasExigeTresSeriesEDesempataPelaPorcentagem() {
        int y = 2007;
        Long f1 = user("rk-f-1", true);
        Long f2 = user("rk-f-2", true);
        Long f3 = user("rk-f-3", true);
        Long vence = user("rk-f-4", true);
        int day = 1;
        // f1 perde 3 de 3; f2 perde 3 de 4; f3 perde só 2 séries (abaixo do mínimo de 3)
        for (Long loser : List.of(f1, f1, f1, f2, f2, f2)) {
            Long id = newSeries(3, "ENCERRADA", y, day);
            seat(id, loser, "A", y);
            seat(id, vence, "B", y);
            game(id, 1, "B", y, day++, new long[]{loser, 1, 1, 1}, new long[]{vence, 1, 1, 1});
        }
        Long ganha = newSeries(3, "ENCERRADA", y, day);
        seat(ganha, f2, "A", y);
        seat(ganha, vence, "B", y);
        game(ganha, 1, "A", y, day++, new long[]{f2, 1, 1, 1}, new long[]{vence, 1, 1, 1});
        for (int i = 0; i < 2; i++) {
            Long id = newSeries(5, "ENCERRADA", y, day);
            seat(id, f3, "A", y);
            seat(id, vence, "B", y);
            game(id, 1, "B", y, day++, new long[]{f3, 1, 1, 1}, new long[]{vence, 1, 1, 1});
        }
        // não contam: cancelada, fechada antes e MD1 (o f1 perderia mais se contassem)
        for (var cfg : List.of(new Object[]{3, "CANCELADA"}, new Object[]{3, "ENCERRADA_ANTES"}, new Object[]{1, "ENCERRADA"})) {
            Long id = newSeries((Integer) cfg[0], (String) cfg[1], y, day);
            seat(id, f1, "A", y);
            seat(id, vence, "B", y);
            game(id, 1, "B", y, day++, new long[]{f1, 1, 1, 1}, new long[]{vence, 1, 1, 1});
        }
        var p = prize(ranking.ranking(window(y)), "fregues");
        assertThat(p.userId()).isEqualTo(f1); // empata em 3 com o f2, mas perdeu 100% contra 75%
        assertThat(p.value()).isEqualTo(3.0);
        assertThat(p.detail()).isEqualTo("perdeu 3 de 3");
        assertThat(p.mode()).isEqualTo("SERIES");
    }

    /** Série com o time A (a) contra o time B (b); winners é a sequência de vencedores, ex.: "AABBA". */
    private Long played(int format, String status, int y, int day, Long a, Long b, String winners) {
        Long id = newSeries(format, status, y, day);
        seat(id, a, "A", y);
        seat(id, b, "B", y);
        for (int n = 1; n <= winners.length(); n++) {
            game(id, n, winners.substring(n - 1, n), y, day, new long[]{a, 1, 1, 1}, new long[]{b, 1, 1, 1});
        }
        return id;
    }

    private List<String> keysOf(int y, Long who) {
        return achievements.hits(window(y)).stream().filter(h -> h.userId() == who).map(AchievementService.Hit::key).toList();
    }

    @Test
    void varridaEVirada() {
        int y = 2008;
        Long a = user("rk-v-a", true);
        Long b = user("rk-v-b", true);
        played(3, "ENCERRADA", y, 1, a, b, "AA"); // varrida 2-0
        played(3, "ENCERRADA", y, 2, a, b, "ABA"); // 2-1: nada
        played(5, "ENCERRADA", y, 3, a, b, "AAA"); // varrida 3-0
        played(5, "ENCERRADA", y, 4, b, a, "BBAAA"); // b perdeu 1 e 2 e ganhou 3-2: virada do b
        played(5, "ENCERRADA", y, 5, a, b, "BABAA"); // perdeu 1 e 3: nada
        played(1, "ENCERRADA", y, 6, a, b, "A"); // MD1 não conta
        played(3, "ENCERRADA_ANTES", y, 7, a, b, "AA"); // fechada antes: nada
        assertThat(keysOf(y, a)).containsExactlyInAnyOrder("varrida", "varrida");
        assertThat(keysOf(y, b)).containsExactly("virada-historica");
        var hit = achievements.hits(window(y)).stream().filter(h -> h.userId() == b).findFirst().orElseThrow();
        assertThat(hit.placar()).isEqualTo("3–2");
        assertThat(hit.at()).isEqualTo(at(y, 4).toInstant());
        var feitas = achievements.hits(window(y)).stream().filter(h -> h.userId() == a && h.key().equals("varrida")).map(AchievementService.Hit::placar).toList();
        assertThat(feitas).containsExactlyInAnyOrder("2–0", "3–0");
        var tot = achievements.totals(b);
        assertThat(tot).extracting(AchievementService.Total::key).containsExactly("varrida", "virada-historica");
        assertThat(tot.get(1).count()).isEqualTo(1);
        assertThat(tot.get(1).lastAt()).isEqualTo(at(y, 4).toInstant());
    }

    @Test
    void quemSaiuAntesDoUltimoJogoNaoGanhaConquistaERankingSoMostraQuemAceitou() {
        int y = 2009;
        Long fica = user("rk-s-fica", true);
        Long saiu = user("rk-s-saiu", true);
        Long oculto = user("rk-s-oculto", false);
        Long rival = user("rk-s-rival", true);
        Long id = newSeries(3, "ENCERRADA", y, 1);
        for (Long u : List.of(fica, saiu, oculto)) seat(id, u, "A", y);
        seat(id, rival, "B", y);
        game(id, 1, "A", y, 1, new long[]{fica, 1, 1, 1}, new long[]{saiu, 1, 1, 1}, new long[]{rival, 1, 1, 1});
        game(id, 2, "A", y, 1, new long[]{fica, 1, 1, 1}, new long[]{oculto, 1, 1, 1}, new long[]{rival, 1, 1, 1}); // o saiu não joga o último
        assertThat(keysOf(y, fica)).containsExactly("varrida");
        assertThat(keysOf(y, saiu)).isEmpty();
        assertThat(keysOf(y, rival)).isEmpty();
        var lista = ranking.ranking(window(y)).achievements();
        assertThat(lista).extracting(RankingService.Achievement::userId).containsExactly(fica); // o oculto não aparece
        assertThat(lista.get(0).title()).isEqualTo("Varrida");
        assertThat(lista.get(0).placar()).isEqualTo("2–0");
    }

    @Test
    void todoPremioTemModo() {
        var all = ranking.ranking(null);
        assertThat(all.prizes()).isNotEmpty().allSatisfy(p -> assertThat(p.mode()).isIn("MAYHEM", "ARENA", "SERIES"));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    private void match(Long night, String matchId, Long u, Long hidden, int placement, int damage) {
        jdbc.update("INSERT INTO arena_matches (night_id, match_id, started_at, queue_id) VALUES (?, ?, ?, 1700)", night, matchId, now());
        Long m = jdbc.queryForObject("SELECT MAX(id) FROM arena_matches", Long.class);
        jdbc.update("INSERT INTO arena_match_players (match_id, user_id, placement, champion, kills, deaths, assists, damage) VALUES (?, ?, ?, 'Ashe', 4, 2, 6, ?)",
                m, u, placement, damage);
        jdbc.update("INSERT INTO arena_match_players (match_id, user_id, placement, champion, kills, deaths, assists, damage) VALUES (?, ?, 1, 'Lux', 9, 0, 9, 99999)",
                m, hidden);
    }

    private RankingService.Row row(RankingService.Ranking r, Long userId) {
        return r.mayhem().stream().filter(x -> x.userId().equals(userId)).findFirst().orElseThrow();
    }
}
