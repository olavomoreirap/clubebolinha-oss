package br.com.clubebolinha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import br.com.clubebolinha.arena.ArenaFetcher;
import br.com.clubebolinha.arena.ArenaService;
import br.com.clubebolinha.profile.Profile;
import br.com.clubebolinha.profile.ProfileRepository;
import br.com.clubebolinha.riot.RiotApiException;
import br.com.clubebolinha.riot.RiotClient;
import br.com.clubebolinha.riot.dto.InfoDto;
import br.com.clubebolinha.riot.dto.MatchDto;
import br.com.clubebolinha.riot.dto.MetaDataDto;
import br.com.clubebolinha.riot.dto.ParticipantDto;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class ArenaTests {

    @Autowired ArenaService service;
    @Autowired ArenaFetcher fetcher;
    @Autowired br.com.clubebolinha.arena.ArenaCloseJob closer;
    @Autowired UserRepository users;
    @Autowired ProfileRepository profiles;
    @Autowired PasswordEncoder encoder;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @MockitoBean RiotClient riot;

    @Test
    void sorteiaTriosSemResortearETrocaMantemOTrio() {
        String me = "ar-sorteio";
        List<Long> ids = players(me, 6);
        Long reserva = players("ar-reserva", 1).get(0);

        assertThatThrownBy(() -> service.create(me, ids.subList(0, 3))).hasMessageContaining("4 a 16");
        var night = service.create(me, ids);
        var teams = night.rounds().get(0).teams();
        assertThat(teams).hasSize(2);
        assertThat(teams).allSatisfy(t -> assertThat(t.members()).hasSize(3));
        assertThat(teams.stream().flatMap(t -> t.members().stream()).map(m -> m.userId()).toList())
                .containsExactlyInAnyOrderElementsOf(ids);

        Long leaving = teams.get(1).members().stream().map(m -> m.userId()).filter(u -> !u.equals(ids.get(0))).findFirst().orElseThrow();
        var after = service.substitute(me, night.id(), leaving, reserva);
        var round = after.rounds().get(0);
        assertThat(round.teams().get(1).members()).extracting(m -> m.userId()).contains(reserva).doesNotContain(leaving);
        assertThat(round.changes()).hasSize(2);
        // quem saiu não volta
        assertThatThrownBy(() -> service.substitute("ar-reserva", night.id(), reserva, leaving)).hasMessageContaining("já esteve");
        assertThatThrownBy(() -> service.cancel("ar-reserva", night.id())).hasMessageContaining("pode cancelar");
        assertThat(service.cancel(me, night.id()).status()).isEqualTo("CANCELADA");
    }

    @Test
    void tamanhosDeTimeDe4a16TriosESobraNoUltimo() {
        var drawer = new br.com.clubebolinha.series.TeamDrawer(new java.util.Random(7));
        assertThat(br.com.clubebolinha.series.TeamDrawer.teamSizes(4)).containsExactly(3, 1);
        assertThat(br.com.clubebolinha.series.TeamDrawer.teamSizes(5)).containsExactly(3, 2);
        assertThat(br.com.clubebolinha.series.TeamDrawer.teamSizes(6)).containsExactly(3, 3);
        assertThat(br.com.clubebolinha.series.TeamDrawer.teamSizes(7)).containsExactly(3, 3, 1);
        assertThat(br.com.clubebolinha.series.TeamDrawer.teamSizes(8)).containsExactly(3, 3, 2);
        assertThat(br.com.clubebolinha.series.TeamDrawer.teamSizes(10)).containsExactly(3, 3, 3, 1);
        assertThat(br.com.clubebolinha.series.TeamDrawer.teamSizes(16)).containsExactly(3, 3, 3, 3, 3, 1);
        for (int n = 4; n <= 16; n++) {
            List<Integer> all = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                all.add(i);
            }
            var teams = drawer.drawTeams(all);
            assertThat(teams.subList(0, teams.size() - 1)).allSatisfy(t -> assertThat(t).hasSize(3));
            assertThat(teams.get(teams.size() - 1).size()).isBetween(1, 3);
            assertThat(teams.stream().flatMap(List::stream).toList()).containsExactlyInAnyOrderElementsOf(all);
        }
        assertThatThrownBy(() -> br.com.clubebolinha.series.TeamDrawer.teamSizes(3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> br.com.clubebolinha.series.TeamDrawer.teamSizes(17)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void proximaRodadaTravadaAteImportarOuPular() {
        String me = "ar-rodada";
        List<Long> ids = players(me, 5);
        var night = service.create(me, ids);
        assertThat(night.rounds().get(0).teams()).extracting(t -> t.members().size()).containsExactlyInAnyOrder(3, 2);
        assertThat(night.canDraw()).isFalse();
        assertThat(night.drawBlock()).contains("Importe a partida");
        assertThatThrownBy(() -> service.drawNext(me, night.id())).hasMessageContaining("Importe a partida");

        var skipped = service.skipRound(me, night.id());
        assertThat(skipped.rounds().get(0).status()).isEqualTo("PULADA");
        assertThat(skipped.canDraw()).isTrue();
        assertThatThrownBy(() -> service.skipRound(me, night.id())).hasMessageContaining("já foi pulada");

        // a lista muda entre rodadas
        Long extra = players("ar-rodada-extra", 1).get(0);
        service.addPlayer(me, night.id(), extra);
        service.removePlayer(me, night.id(), ids.get(1));
        var next = service.drawNext(me, night.id());
        assertThat(next.rounds()).hasSize(2);
        assertThat(next.rounds().get(1).teams().stream().flatMap(t -> t.members().stream()).map(m -> m.userId()).toList())
                .contains(extra).doesNotContain(ids.get(1)).hasSize(5);
        // sem re-sorteio dentro da rodada
        assertThatThrownBy(() -> service.drawNext(me, night.id())).hasMessageContaining("Importe a partida");
        assertThatThrownBy(() -> service.skipRound("ar-rodada-extra", night.id())).hasMessageContaining("pode pular");
    }

    @Test
    void partidaVaiParaARodadaCertaPeloHorario() throws Exception {
        String me = "ar-link";
        List<Long> ids = players(me, 6);
        var night = service.create(me, ids);
        Instant created = night.createdAt();
        String p1 = "puuid-" + me;
        String p2 = "puuid-" + me + "-1";
        String p3 = "puuid-" + me + "-2";
        var third = new java.util.concurrent.atomic.AtomicBoolean(false);
        when(riot.matchIds(anyString(), any(), any(), anyInt(), anyInt(), anyInt())).thenAnswer(i ->
                i.getArgument(0).equals(p1) && i.getArgument(3).equals(1740)
                        ? (third.get() ? List.of("BR1_L1", "BR1_L2", "BR1_L3") : List.of("BR1_L1", "BR1_L2")) : List.of());
        when(riot.match("BR1_L1")).thenReturn(match("BR1_L1", created.toEpochMilli() + 1, 1740, "CHERRY",
                part(p1, "Briar", 1, 101, 3, 4200, 25), part(p2, "Ahri", 1, 101, 2, 3100, 18)));
        // segunda partida dentro da rodada 1: sobra, vai para "outras partidas"
        when(riot.match("BR1_L2")).thenReturn(match("BR1_L2", created.toEpochMilli() + 2, 1740, "CHERRY",
                part(p1, "Briar", 2, 101, 3, 4200, 25), part(p3, "Ahri", 2, 101, 2, 3100, 18)));
        assertThat(fetcher.fetch(night.id(), Instant.now().plusSeconds(5)).imported()).isEqualTo(2);
        var d = service.get(me, night.id());
        assertThat(d.rounds().get(0).status()).isEqualTo("JOGADA");
        assertThat(d.rounds().get(0).match().matchId()).isEqualTo("BR1_L1");
        assertThat(d.rounds().get(0).match().players()).allSatisfy(p -> assertThat(p.team()).isPositive());
        assertThat(d.otherMatches()).extracting(m -> m.matchId()).containsExactly("BR1_L2");

        // agora pode sortear; a partida nova, depois do sorteio, cai na rodada 2
        Thread.sleep(20);
        var d2 = service.drawNext(me, night.id());
        Instant drawn = d2.rounds().get(1).drawnAt();
        when(riot.match("BR1_L3")).thenReturn(match("BR1_L3", drawn.toEpochMilli() + 1, 1740, "CHERRY",
                part(p1, "Briar", 1, 101, 3, 4200, 25), part(p2, "Ahri", 2, 101, 2, 3100, 18)));
        third.set(true);
        assertThat(fetcher.fetch(night.id(), Instant.now().plusSeconds(5)).imported()).isEqualTo(1);
        var d3 = service.get(me, night.id());
        assertThat(d3.rounds().get(0).match().matchId()).isEqualTo("BR1_L1");
        assertThat(d3.rounds().get(1).match().matchId()).isEqualTo("BR1_L3");
    }

    @Test
    void importaPartidaCherryIgnoraComUmSoJogadorENaoDuplica() throws Exception {
        String me = "ar-import";
        List<Long> ids = players(me, 6);
        var night = service.create(me, ids);
        Thread.sleep(30);
        long start = Instant.now().toEpochMilli() - 5;
        long nightStart = service.get(me, night.id()).createdAt().toEpochMilli();
        start = Math.max(start, nightStart + 1);

        String p1 = "puuid-" + me;
        String p2 = "puuid-" + me + "-1";
        String p3 = "puuid-" + me + "-2";
        when(riot.matchIds(eq(p1), any(), any(), eq(1740), anyInt(), anyInt())).thenReturn(List.of("BR1_100", "BR1_101"));
        when(riot.matchIds(eq(p1), any(), any(), eq(1750), anyInt(), anyInt())).thenReturn(List.of());
        when(riot.matchIds(anyString(), any(), any(), anyInt(), anyInt(), anyInt())).thenAnswer(i -> {
            return i.getArgument(0).equals(p1) ? (i.getArgument(3).equals(1740) ? List.of("BR1_100", "BR1_101") : List.of())
                    : List.of();
        });
        when(riot.match("BR1_100")).thenReturn(match("BR1_100", start, 1740, "CHERRY",
                part(p1, "Briar", 1, 101, 3, 4200, 25), part(p2, "Ahri", 1, 101, 2, 3100, 18),
                part("puuid-estranho", "Zed", 2, 0, 0, 0, 0)));
        // só um jogador da noite: ignorada
        when(riot.match("BR1_101")).thenReturn(match("BR1_101", start, 1740, "CHERRY",
                part(p3, "Ahri", 3, 0, 0, 0, 0), part("puuid-estranho", "Zed", 2, 0, 0, 0, 0)));

        var r = fetcher.fetch(night.id(), Instant.now().plusSeconds(5));
        assertThat(r.imported()).isEqualTo(1);
        var d = service.get(me, night.id());
        assertThat(d.rounds().get(0).match()).isNotNull();
        var m = d.rounds().get(0).match();
        assertThat(m.players()).hasSize(2);
        var first = m.players().get(0);
        assertThat(first.placement()).isEqualTo(1);
        assertThat(first.damage()).isEqualTo(25000);
        assertThat(first.items()).hasSize(7).startsWith(3031, 3006);
        assertThat(first.augments()).hasSize(6);
        assertThat(first.augments().get(0).id()).isEqualTo(77);
        assertThat(first.augments().get(5)).isNull();
        assertThat(d.lastFetchedAt()).isNotNull();

        // cura e escudo em aliados: gravados quando a Riot manda, nulo quando não manda
        var support = jdbc.queryForList("select champion, heal_teammates, shield_teammates from arena_match_players where user_id = ? or user_id = ?", ids.get(0), ids.get(1));
        assertThat(support).hasSize(2);
        var briar = support.stream().filter(row -> "Briar".equals(row.get("champion"))).findFirst().orElseThrow();
        assertThat(((Number) briar.get("heal_teammates")).intValue()).isEqualTo(300);
        assertThat(((Number) briar.get("shield_teammates")).intValue()).isEqualTo(150);
        var ahri = support.stream().filter(row -> "Ahri".equals(row.get("champion"))).findFirst().orElseThrow();
        assertThat(ahri.get("heal_teammates")).isNull();
        assertThat(ahri.get("shield_teammates")).isNull();

        // segunda busca não duplica
        assertThat(fetcher.fetch(night.id(), Instant.now().plusSeconds(5)).imported()).isZero();
        assertThat(service.get(me, night.id()).rounds().get(0).match()).isNotNull();
        assertThat(service.get(me, night.id()).otherMatches()).isEmpty();

        // o ícone da partida atualiza o perfil
        Long uid = ids.get(0);
        assertThat(profiles.findById(uid).orElseThrow().getProfileIconId()).isIn(4500, 4501);
    }

    @Test
    void noiteVencidaFechaQuandoAlguemAbreComAHoraDeCriacaoMais6h() {
        String me = "ar-vencida";
        var night = service.create(me, players(me, 4));
        jdbc.update("update arena_nights set created_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofHours(8))), night.id());
        closer.closeOnView();
        var closed = service.get(me, night.id());
        assertThat(closed.status()).isEqualTo("ENCERRADA");
        assertThat(closed.closedAt()).isEqualTo(closed.createdAt().plus(Duration.ofHours(6)));
    }

    @Test
    void respeitaRetryAfterNo429() {
        String me = "ar-429";
        List<Long> ids = players(me, 6);
        var night = service.create(me, ids);
        when(riot.matchIds(anyString(), any(), any(), anyInt(), anyInt(), anyInt()))
                .thenThrow(new RiotApiException(HttpStatus.TOO_MANY_REQUESTS, "limite", null, Duration.ZERO));
        var r = fetcher.fetch(night.id(), Instant.now());
        assertThat(r.imported()).isZero();
        assertThat(service.get(me, night.id()).lastFetchNote()).contains("Riot pediu para esperar");
    }

    @Test
    void soAdminExcluiNoiteEncerradaComOsFilhos() throws Exception {
        String me = "ar-apaga";
        List<Long> ids = players(me, 4);
        users.save(new AppUser("ar-apaga-admin", encoder.encode("x-senha-123"), Role.ADMIN, false));
        var night = service.create(me, ids);
        var other = service.create(me, ids);
        String p1 = "puuid-" + me;
        when(riot.matchIds(anyString(), any(), any(), anyInt(), anyInt(), anyInt())).thenAnswer(i ->
                i.getArgument(0).equals(p1) && i.getArgument(3).equals(1740) ? List.of("BR1_D1") : List.of());
        when(riot.match("BR1_D1")).thenReturn(match("BR1_D1", night.createdAt().toEpochMilli() + 1, 1740, "CHERRY",
                part(p1, "Briar", 1, 101, 3, 4200, 25), part(p1 + "-1", "Ahri", 1, 101, 2, 3100, 18)));
        assertThat(fetcher.fetch(night.id(), Instant.now().plusSeconds(5)).imported()).isEqualTo(1);

        assertThatThrownBy(() -> service.delete("ar-apaga-admin", night.id()))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);
        service.cancel(me, night.id());
        assertThatThrownBy(() -> service.delete(me, night.id()))
                .hasFieldOrPropertyWithValue("status", HttpStatus.FORBIDDEN);
        service.delete("ar-apaga-admin", night.id());

        assertThat(service.list()).extracting(n -> n.id()).contains(other.id()).doesNotContain(night.id());
        assertThat(service.get(me, other.id()).rounds()).hasSize(1);
        for (String table : List.of("arena_matches", "arena_rounds", "arena_players")) {
            assertThat(jdbc.queryForObject("select count(*) from " + table + " where night_id = ?", Long.class, night.id()))
                    .isZero();
        }
        assertThatThrownBy(() -> service.delete("ar-apaga-admin", night.id()))
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
        service.cancel(me, other.id());
    }

    @Test
    void sorteioDeGruposDividePorTres() {
        var drawer = new br.com.clubebolinha.series.TeamDrawer(new java.util.Random(3));
        var groups = drawer.drawGroups(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9), 3);
        assertThat(groups).hasSize(3).allSatisfy(g -> assertThat(g).hasSize(3));
        assertThat(new HashSet<>(groups.stream().flatMap(List::stream).toList())).hasSize(9);
        assertThatThrownBy(() -> drawer.drawGroups(List.of(1, 2, 3, 4), 3)).isInstanceOf(IllegalArgumentException.class);
    }

    private static ParticipantDto part(String puuid, String champ, int placement, int icon, int kills, int dmg, int heal) {
        return new ParticipantDto(puuid, "Fulano", "BR1", champ, kills, 1, 2, null, null, 1, placement, placement, 900,
                dmg == 4200 ? 25000 : dmg, heal, icon == 0 ? null : (puuid.endsWith("-1") ? 4501 : 4500),
                3031, 3006, null, null, null, null, 0, 77, 88, null, null, null, null,
                heal == 25 ? 300 : null, heal == 25 ? 150 : null);
    }

    private static MatchDto match(String id, long startMs, int queue, String mode, ParticipantDto... ps) {
        return new MatchDto(new MetaDataDto("2", id, List.of()), new InfoDto(null, startMs, 900L, null, 1L, mode, "x", startMs,
                "MATCHED_GAME", "15.1", 30, List.of(ps), "BR1", queue, null));
    }

    private List<Long> players(String first, int n) {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String name = i == 0 ? first : first + "-" + i;
            AppUser u = users.findByUsername(name)
                    .orElseGet(() -> users.save(new AppUser(name, encoder.encode("x-senha-123"), Role.PLAYER, false)));
            Profile p = profiles.findById(u.getId()).orElseGet(() -> new Profile(u.getId()));
            p.linkRiot("puuid-" + name, name, "BR1");
            profiles.save(p);
            ids.add(u.getId());
        }
        return ids;
    }
}
