package br.com.clubebolinha;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.clubebolinha.inicio.InicioService;
import br.com.clubebolinha.profile.Profile;
import br.com.clubebolinha.profile.ProfileRepository;
import br.com.clubebolinha.series.SeriesGame;
import br.com.clubebolinha.series.SeriesService;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class InicioTests {

    @Autowired br.com.clubebolinha.profile.ProfileService profileService;
    @Autowired InicioService inicio;
    @Autowired SeriesService series;
    @Autowired UserRepository users;
    @Autowired ProfileRepository profiles;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    private Long user(String name) {
        AppUser u = users.findByUsername(name)
                .orElseGet(() -> users.save(new AppUser(name, encoder.encode("x-senha-123"), Role.PLAYER, false)));
        Profile p = profiles.findById(u.getId()).orElseGet(() -> new Profile(u.getId()));
        p.linkRiot("puuid-" + name, name, "BR1");
        profiles.save(p);
        return u.getId();
    }

    private void key(Long userId, Instant lastUsed) {
        jdbc.update("DELETE FROM programinha_keys WHERE user_id = ?", userId);
        jdbc.update("INSERT INTO programinha_keys (user_id, key_hash, created_at, last_used_at) VALUES (?, ?, ?, ?)",
                userId, "hash-" + userId, OffsetDateTime.now(ZoneOffset.UTC).minusDays(30),
                lastUsed == null ? null : OffsetDateTime.ofInstant(lastUsed, ZoneOffset.UTC));
    }

    @Test
    void ultimosJogosDaArenaDizemQualPartida() {
        Long me = user("ic-arena");
        OffsetDateTime at = OffsetDateTime.now(ZoneOffset.UTC);
        jdbc.update("INSERT INTO arena_nights (status, creator_id, created_at) VALUES ('CANCELADA', ?, ?)", me, at);
        Long night = jdbc.queryForObject("SELECT MAX(id) FROM arena_nights WHERE creator_id = ?", Long.class, me);
        jdbc.update("INSERT INTO arena_matches (night_id, match_id, started_at, queue_id) VALUES (?, 'BR1_ULTIMOS', ?, 1750)", night, at);
        Long match = jdbc.queryForObject("SELECT id FROM arena_matches WHERE night_id = ?", Long.class, night);
        jdbc.update("INSERT INTO arena_match_players (match_id, user_id, placement, champion, kills, deaths, assists) "
                + "VALUES (?, ?, 1, 'Ahri', 1, 2, 3)", match, me);

        assertThat(inicio.inicio("ic-arena", Instant.now()).ultimosJogos()).singleElement().satisfies(j -> {
            assertThat(j.nightId()).isEqualTo(night);
            assertThat(j.matchId()).isEqualTo("BR1_ULTIMOS");
            assertThat(j.gameNumber()).isNull();
        });
        // não deixa resto para os testes que contam noites
        jdbc.update("DELETE FROM arena_match_players WHERE match_id = ?", match);
        jdbc.update("DELETE FROM arena_matches WHERE id = ?", match);
        jdbc.update("DELETE FROM arena_nights WHERE id = ?", night);
    }

    @Test
    void listaDeSorteioDizQuandoCadaUmJogouPorUltimo() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) ids.add(user("lp-" + i));
        Long soArena = user("lp-arena");
        Long nunca = user("lp-nunca");
        Long id = series.create("lp-0", 1, ids).id();
        var d = series.get("lp-0", id);
        var lines = new ArrayList<SeriesService.PlayerLine>();
        for (var m : d.teamA()) lines.add(new SeriesService.PlayerLine(m.userId(), "Ashe", 5, 3, 7, null, null));
        for (var m : d.teamB()) lines.add(new SeriesService.PlayerLine(m.userId(), "Lux", 2, 6, 4, 120, 14));
        series.registerGame(id, "A", 1500, SeriesGame.Source.MANUAL, null, lines);

        OffsetDateTime later = OffsetDateTime.now(ZoneOffset.UTC).plusHours(1).truncatedTo(ChronoUnit.SECONDS);
        OffsetDateTime before = later.minusDays(3);
        jdbc.update("INSERT INTO arena_nights (status, creator_id, created_at) VALUES ('CANCELADA', ?, ?)", soArena, before);
        Long night = jdbc.queryForObject("SELECT MAX(id) FROM arena_nights WHERE creator_id = ?", Long.class, soArena);
        Long recent = arenaMatch(night, "BR1_LP1", later, soArena, ids.get(1));
        Long old = arenaMatch(night, "BR1_LP2", before, ids.get(2));

        Map<Long, Instant> last = new HashMap<>();
        profileService.listedPlayers().forEach(p -> last.put(p.userId(), p.lastPlayedAt()));
        Instant mayhem = last.get(ids.get(0));
        assertThat(mayhem).isNotNull().isBefore(later.toInstant()).isAfter(before.toInstant()); // só Mayhem
        assertThat(last.get(soArena)).isEqualTo(later.toInstant()); // só Arena
        assertThat(last.get(ids.get(1))).isEqualTo(later.toInstant()); // os dois: Arena mais nova
        assertThat(last.get(ids.get(2))).isEqualTo(mayhem); // os dois: Mayhem mais novo
        assertThat(last).containsEntry(nunca, null);

        for (Long match : List.of(recent, old)) {
            jdbc.update("DELETE FROM arena_match_players WHERE match_id = ?", match);
            jdbc.update("DELETE FROM arena_matches WHERE id = ?", match);
        }
        jdbc.update("DELETE FROM arena_nights WHERE id = ?", night);
        jdbc.update("UPDATE series SET status = 'CANCELADA' WHERE id = ?", id);
    }

    private Long arenaMatch(Long night, String matchId, OffsetDateTime at, Long... players) {
        jdbc.update("INSERT INTO arena_matches (night_id, match_id, started_at, queue_id) VALUES (?, ?, ?, 1750)", night, matchId, at);
        Long match = jdbc.queryForObject("SELECT id FROM arena_matches WHERE match_id = ?", Long.class, matchId);
        for (Long p : players) {
            jdbc.update("INSERT INTO arena_match_players (match_id, user_id, placement, champion, kills, deaths, assists) "
                    + "VALUES (?, ?, 1, 'Ahri', 1, 2, 3)", match, p);
        }
        return match;
    }

    @Test
    void avisoDoProgramaESemNadaAberto() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) ids.add(user("ic-" + i));
        Long id = series.create("ic-0", 3, ids).id();
        var d = series.get("ic-0", id);
        var lines = new ArrayList<SeriesService.PlayerLine>();
        for (var m : d.teamA()) lines.add(new SeriesService.PlayerLine(m.userId(), "Ashe", 5, 3, 7, null, null));
        for (var m : d.teamB()) lines.add(new SeriesService.PlayerLine(m.userId(), "Lux", 2, 6, 4, 120, 14));
        series.registerGame(id, "A", 1500, SeriesGame.Source.MANUAL, null, lines);
        Instant now = Instant.now();

        // sem chave: avisa
        jdbc.update("DELETE FROM programinha_keys WHERE user_id IN (?, ?, ?, ?)", ids.get(0), ids.get(1), ids.get(2), ids.get(3));
        var semChave = inicio.inicio("ic-0", now).programinha();
        assertThat(semChave.warn()).isTrue();
        assertThat(semChave.reason()).isEqualTo("SEM_CHAVE");

        // chave usada agora: não avisa
        key(ids.get(1), now);
        assertThat(inicio.inicio("ic-1", now).programinha().warn()).isFalse();

        // chave parada há 8 dias e jogou nos últimos 7: avisa
        key(ids.get(2), now.minus(8, ChronoUnit.DAYS));
        var parada = inicio.inicio("ic-2", now).programinha();
        assertThat(parada.warn()).isTrue();
        assertThat(parada.reason()).isEqualTo("PARADA");

        // chave parada, mas ninguém jogou nos últimos 7 dias (olhando daqui a 20 dias): não avisa
        key(ids.get(3), now.minus(8, ChronoUnit.DAYS));
        assertThat(inicio.inicio("ic-3", now.plus(20, ChronoUnit.DAYS)).programinha().warn()).isFalse();

        // série aberta aparece em "agora" com o time de quem pergunta
        var aberta = inicio.inicio("ic-0", now).agora().series().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
        assertThat(aberta.scoreA()).isEqualTo(1);
        assertThat(aberta.currentGame()).isEqualTo(2);
        assertThat(aberta.myTeam()).isNotNull();
        assertThat(aberta.teams()).hasSize(2);
        assertThat(inicio.inicio("ic-0", now).meuMes().atual().games()).isEqualTo(1);
        assertThat(inicio.inicio("ic-0", now).ultimosJogos()).singleElement().satisfies(j -> {
            assertThat(j.seriesId()).isEqualTo(id);
            assertThat(j.gameNumber()).isEqualTo(1);
            assertThat(j.matchId()).isNull();
        });

        // fechada: some de "agora"
        jdbc.update("UPDATE series SET status = 'CANCELADA' WHERE id = ?", id);
        assertThat(inicio.inicio("ic-0", now).agora().series()).noneMatch(s -> s.id().equals(id));

        // quem nunca jogou: blocos vazios, sem erro
        Long novo = user("ic-novo");
        var vazio = inicio.inicio("ic-novo", now);
        assertThat(vazio.meuMes().atual().games()).isZero();
        assertThat(vazio.meuMes().last5()).isEmpty();
        assertThat(vazio.ultimosJogos()).isEmpty();
        assertThat(novo).isNotNull();
    }
}
