package br.com.clubebolinha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.clubebolinha.arena.ArenaFetcher;
import br.com.clubebolinha.arena.ArenaService;
import br.com.clubebolinha.bode.BodeService;
import br.com.clubebolinha.profile.Profile;
import br.com.clubebolinha.profile.ProfileRepository;
import br.com.clubebolinha.ranking.RankingService;
import br.com.clubebolinha.riot.RiotClient;
import br.com.clubebolinha.riot.dto.InfoDto;
import br.com.clubebolinha.riot.dto.MatchDto;
import br.com.clubebolinha.riot.dto.MetaDataDto;
import br.com.clubebolinha.riot.dto.ParticipantDto;
import br.com.clubebolinha.series.SeriesGame;
import br.com.clubebolinha.series.SeriesService;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BodeTests {

    @Autowired BodeService bode;
    @Autowired SeriesService series;
    @Autowired ArenaService arena;
    @Autowired ArenaFetcher fetcher;
    @Autowired RankingService ranking;
    @Autowired UserRepository users;
    @Autowired ProfileRepository profiles;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean RiotClient riot;
    @Autowired MockMvc mvc;

    @Test
    void consultaDaVotacaoSoRevelaDepoisDeFechadaEExigeLogin() throws Exception {
        List<Long> ids = players("bd-h", 10);
        var d = series.get("bd-h", md1("bd-h", ids));
        Long vote = d.bode().id();
        String voter = username(d.teamA().get(0).userId());
        Long loser = d.teamB().get(0).userId();
        bode.vote(voter, vote, loser);

        var open = bode.get(username(d.teamA().get(1).userId()), vote);
        assertThat(open.open()).isTrue();
        assertThat(open.voted()).isEqualTo(1);
        assertThat(open.myVote()).isNull();
        assertThat(open.results()).isNull();
        assertThat(open.bodes()).isNull();

        jdbc.update("update bode_votacoes set closes_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(1)), vote);
        var closed = bode.get(voter, vote);
        assertThat(closed.open()).isFalse();
        assertThat(closed.results()).extracting(BodeService.Tally::userId).containsExactly(loser);

        assertThatThrownBy(() -> bode.get(voter, 999_999L)).hasMessageContaining("não encontrada");
        mvc.perform(get("/api/bode/" + vote)).andExpect(status().isUnauthorized());
    }

    @Test
    void serieEncerradaAbreVotacaoTodosVotamFechaEPremioApareceNoRanking() {
        List<Long> ids = players("bd-a", 10);
        Long id = md1("bd-a", ids);
        var d = series.get("bd-a", id);
        assertThat(d.bode().open()).isTrue();
        assertThat(d.bode().voters()).isEqualTo(10);
        List<Long> losers = d.teamB().stream().map(SeriesService.Member::userId).toList();
        Long culpado = losers.get(0);
        for (Long voter : ids) {
            bode.vote(username(voter), d.bode().id(), voter.equals(culpado) ? losers.get(1) : culpado);
        }
        var closed = series.get("bd-a", id).bode();
        assertThat(closed.open()).isFalse();
        assertThat(closed.bodes()).containsExactly(culpado);
        assertThat(closed.results()).extracting(BodeService.Tally::votes).containsExactly(9, 1);
        assertThat(ranking.ranking(null).prizes()).filteredOn(p -> p.key().equals("bode-mayhem")).singleElement()
                .satisfies(p -> {
                    assertThat(p.userId()).isEqualTo(culpado);
                    assertThat(p.value()).isEqualTo(1);
                });
    }

    @Test
    void recusaQuemNaoJogouVotoEmSiEmVencedorEVotacaoFechada() {
        List<Long> ids = players("bd-b", 10);
        Long fora = players("bd-b-fora", 1).get(0);
        Long id = md1("bd-b", ids);
        var d = series.get("bd-b", id);
        Long vote = d.bode().id();
        Long winner = d.teamA().get(0).userId();
        Long loser = d.teamB().get(0).userId();
        assertThatThrownBy(() -> bode.vote(username(fora), vote, loser)).hasMessageContaining("Só quem jogou");
        assertThatThrownBy(() -> bode.vote(username(loser), vote, loser)).hasMessageContaining("outra pessoa");
        assertThatThrownBy(() -> bode.vote(username(loser), vote, winner)).hasMessageContaining("outra pessoa");
        jdbc.update("update bode_votacoes set closes_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(1)), vote);
        assertThatThrownBy(() -> bode.vote(username(winner), vote, loser)).hasMessageContaining("já fechou");
    }

    @Test
    void votacaoAbertaNaoMostraContagemPorPessoaNemQuemVotouEmQuem() {
        List<Long> ids = players("bd-c", 10);
        Long id = md1("bd-c", ids);
        var d = series.get("bd-c", id);
        Long loser = d.teamB().get(0).userId();
        bode.vote(username(d.teamA().get(0).userId()), d.bode().id(), loser);
        var other = series.get(username(d.teamA().get(1).userId()), id).bode();
        assertThat(other.voted()).isEqualTo(1);
        assertThat(other.myVote()).isNull();
        assertThat(other.results()).isNull();
        assertThat(other.bodes()).isNull();
    }

    @Test
    void naArenaOPrimeiroColocadoNaoPodeSerVotado() throws Exception {
        List<Long> ids = players("bd-d", 4);
        var night = arena.create("bd-d", ids);
        List<ParticipantDto> parts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            parts.add(part("puuid-" + username(ids.get(i)), i < 2 ? 1 : 2));
        }
        when(riot.matchIds(anyString(), any(), any(), anyInt(), anyInt(), anyInt())).thenReturn(List.of("BR1_BODE"));
        long start = night.createdAt().toEpochMilli() + 1;
        when(riot.match("BR1_BODE")).thenReturn(new MatchDto(new MetaDataDto("2", "BR1_BODE", List.of()),
                new InfoDto(null, start, 900L, null, 1L, "CHERRY", "x", start, "MATCHED_GAME", "15.1", 30, parts, "BR1", 1740, null)));
        assertThat(fetcher.fetch(night.id(), Instant.now().plusSeconds(5)).imported()).isEqualTo(1);

        var view = arena.get("bd-d", night.id()).rounds().get(0).match().bode();
        assertThat(view.voters()).isEqualTo(4);
        assertThat(view.candidates()).extracting(BodeService.Person::userId).containsExactlyInAnyOrder(ids.get(2), ids.get(3));
        assertThatThrownBy(() -> bode.vote(username(ids.get(2)), view.id(), ids.get(0))).hasMessageContaining("outra pessoa");
    }

    @Test
    void correcaoQueTrocaOPerdedorApagaOsVotosEAbreOutraVotacao() {
        List<Long> ids = players("bd-e", 10);
        users.findByUsername("bd-e-admin")
                .orElseGet(() -> users.save(new AppUser("bd-e-admin", encoder.encode("x-senha-123"), Role.ADMIN, false)));
        Long id = md1("bd-e", ids);
        var d = series.get("bd-e", id);
        Long before = d.bode().id();
        bode.vote(username(d.teamA().get(0).userId()), before, d.teamB().get(0).userId());
        var lines = d.games().get(0).players().stream()
                .map(p -> new SeriesService.PlayerLine(p.userId(), p.champion(), p.kills(), p.deaths(), p.assists(), p.cs(), p.level()))
                .toList();

        var sameLoser = series.editGame("bd-e-admin", id, 1, "A", 100, lines);
        assertThat(sameLoser.bode().id()).isEqualTo(before);
        assertThat(sameLoser.bode().voted()).isEqualTo(1);

        var fixed = series.editGame("bd-e-admin", id, 1, "B", 100, lines);
        assertThat(fixed.bode().id()).isNotEqualTo(before);
        assertThat(fixed.bode().voted()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from bode_votos where votacao_id = ?", Integer.class, before)).isZero();
    }

    @Test
    void excluirSerieENoiteLevaJuntoAVotacaoDoBode() throws Exception {
        List<Long> ten = players("bd-f", 10);
        users.save(new AppUser("bd-f-admin", encoder.encode("x-senha-123"), Role.ADMIN, false));
        Long serie = md1("bd-f", ten);
        var d = series.get("bd-f", serie);
        Long serieVote = d.bode().id();
        bode.vote(username(d.teamA().get(0).userId()), serieVote, d.teamB().get(0).userId());

        List<Long> ids = players("bd-g", 4);
        var night = arena.create("bd-g", ids);
        List<ParticipantDto> parts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            parts.add(part("puuid-" + username(ids.get(i)), i < 2 ? 1 : 2));
        }
        when(riot.matchIds(anyString(), any(), any(), anyInt(), anyInt(), anyInt())).thenReturn(List.of("BR1_APAGA"));
        long start = night.createdAt().toEpochMilli() + 1;
        when(riot.match("BR1_APAGA")).thenReturn(new MatchDto(new MetaDataDto("2", "BR1_APAGA", List.of()),
                new InfoDto(null, start, 900L, null, 1L, "CHERRY", "x", start, "MATCHED_GAME", "15.1", 30, parts, "BR1", 1740, null)));
        assertThat(fetcher.fetch(night.id(), Instant.now().plusSeconds(5)).imported()).isEqualTo(1);
        Long arenaVote = arena.get("bd-g", night.id()).rounds().get(0).match().bode().id();
        bode.vote(username(ids.get(0)), arenaVote, ids.get(2));
        arena.cancel("bd-g", night.id());

        series.delete("bd-f-admin", serie);
        arena.delete("bd-f-admin", night.id());

        for (Long vote : List.of(serieVote, arenaVote)) {
            assertThat(jdbc.queryForObject("select count(*) from bode_votacoes where id = ?", Integer.class, vote)).isZero();
            assertThat(jdbc.queryForObject("select count(*) from bode_votos where votacao_id = ?", Integer.class, vote)).isZero();
        }
    }

    private Long md1(String creator, List<Long> ids) {
        Long id = series.create(creator, 1, ids).id();
        var d = series.get(creator, id);
        var lines = new ArrayList<SeriesService.PlayerLine>();
        for (var m : d.teamA()) lines.add(new SeriesService.PlayerLine(m.userId(), "Ashe", 5, 3, 7, null, null));
        for (var m : d.teamB()) lines.add(new SeriesService.PlayerLine(m.userId(), "Lux", 2, 6, 4, 120, 14));
        series.registerGame(id, "A", 1500, SeriesGame.Source.MANUAL, null, lines);
        return id;
    }

    private String username(Long id) {
        return users.findById(id).orElseThrow().getUsername();
    }

    private static ParticipantDto part(String puuid, int placement) {
        return new ParticipantDto(puuid, "Fulano", "BR1", "Ahri", 1, 1, 2, null, null, 1, placement, placement, 900,
                1000, 10, null, 3031, null, null, null, null, null, 0, 77, null, null, null, null, null, null, null);
    }

    private List<Long> players(String first, int n) {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String name = i == 0 ? first : first + "-" + i;
            AppUser u = users.findByUsername(name)
                    .orElseGet(() -> users.save(new AppUser(name, encoder.encode("x-senha-123"), Role.PLAYER, false)));
            Profile p = profiles.findById(u.getId()).orElseGet(() -> new Profile(u.getId()));
            p.linkRiot("puuid-" + name, name, "BR1");
            p.setShowInRanking(true);
            profiles.save(p);
            ids.add(u.getId());
        }
        return ids;
    }
}
