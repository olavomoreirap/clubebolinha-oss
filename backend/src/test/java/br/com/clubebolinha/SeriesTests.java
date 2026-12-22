package br.com.clubebolinha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.clubebolinha.series.Series;
import br.com.clubebolinha.series.SeriesGame;
import br.com.clubebolinha.series.SeriesService;
import br.com.clubebolinha.series.TeamDrawer;
import br.com.clubebolinha.profile.Profile;
import br.com.clubebolinha.profile.ProfileRepository;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class SeriesTests {

    @Autowired SeriesService service;
    private String actor = "sr-criador";
    @Autowired UserRepository users;
    @Autowired ProfileRepository profiles;
    @Autowired PasswordEncoder encoder;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void sorteioDe10ViraCincoMaisCincoSemRepetir() {
        List<Integer> ten = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        var teams = new TeamDrawer(new Random(7)).draw(ten);
        assertThat(teams.a()).hasSize(5);
        assertThat(teams.b()).hasSize(5);
        var all = new HashSet<>(teams.a());
        all.addAll(teams.b());
        assertThat(all).containsExactlyInAnyOrderElementsOf(ten);
        assertThatThrownBy(() -> new TeamDrawer(new Random(7)).draw(ten.subList(0, 9)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void md3EncerraEmDoisEmd5EmTres() {
        String creator = "sr-criador";
        List<Long> ids = createTenPlayers(creator);

        Long md3 = service.create(creator, 3, ids).id();
        win(md3, "A");
        assertThat(win(md3, "B").getStatus()).isEqualTo(Series.Status.ABERTA);
        assertThat(win(md3, "A").getStatus()).isEqualTo(Series.Status.ENCERRADA);
        assertThatThrownBy(() -> win(md3, "A")).hasMessageContaining("acabou");

        Long md5 = service.create(creator, null, ids).id();
        assertThat(service.get(creator, md5).format()).isEqualTo(5);
        win(md5, "B");
        win(md5, "B");
        assertThat(win(md5, "A").getStatus()).isEqualTo(Series.Status.ABERTA);
        assertThat(win(md5, "B").getStatus()).isEqualTo(Series.Status.ENCERRADA);
        var d = service.get(creator, md5);
        assertThat(d.winsA()).isEqualTo(1);
        assertThat(d.winsB()).isEqualTo(3);
    }

    @Test
    void cancelarSoCriadorOuAdmin() {
        String creator = "sr-dono";
        actor = creator;
        List<Long> ids = createTenPlayers(creator);
        Long md3 = service.create(creator, 3, ids).id();
        win(md3, "A");
        users.save(new AppUser("sr-outro", encoder.encode("x-senha-123"), Role.PLAYER, false));
        assertThatThrownBy(() -> service.cancel("sr-outro", md3)).hasMessageContaining("pode cancelar");
        assertThat(service.cancel(creator, md3).status()).isEqualTo("CANCELADA");
    }

    @Test
    void trocaDeJogadorMantemOTimeEOJogoNovoAceitaQuemEntrou() {
        String creator = "sr-troca";
        actor = creator;
        List<Long> ids = createTenPlayers(creator);
        Long reserva = createTenPlayers("sr-reserva").get(0);
        Long id = service.create(creator, 5, ids).id();
        win(id, "A");
        var antes = service.get(creator, id);
        var saiu = antes.teamB().stream()
                .filter(m -> !m.userId().equals(ids.get(0))).findFirst().orElseThrow(); // quem sai nunca é o criador (que continua agindo)
        var depois = service.substitute(creator, id, saiu.userId(), reserva);
        assertThat(depois.teamB()).extracting(SeriesService.Member::userId).contains(reserva).doesNotContain(saiu.userId());
        assertThat(depois.teamA()).hasSize(5);
        assertThat(depois.teamB()).hasSize(5);
        // a lista mostra os 2 times atuais: entrou quem entrou, saiu quem saiu
        var linha = service.list().stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow();
        assertThat(linha.teamA()).hasSize(5);
        assertThat(linha.teamB()).hasSize(5).extracting(SeriesService.TeamMember::userId).contains(reserva).doesNotContain(saiu.userId());
        assertThat(depois.changes()).extracting(SeriesService.Change::kind).containsExactlyInAnyOrder("SAIU", "ENTROU");
        assertThat(depois.changes()).allMatch(c -> c.afterGame() == 1);
        win(id, "B"); // o jogo 2 usa o time atualizado
        var fim = service.get(creator, id);
        assertThat(fim.games().get(0).players()).extracting(SeriesService.GamePlayerView::userId).contains(saiu.userId());
        assertThat(fim.games().get(1).players()).extracting(SeriesService.GamePlayerView::userId).contains(reserva)
                .doesNotContain(saiu.userId());
        // quem saiu não volta, nem pode entrar quem já está
        assertThatThrownBy(() -> service.substitute(creator, id, reserva, saiu.userId())).hasMessageContaining("já esteve");
        assertThatThrownBy(() -> service.substitute(creator, id, saiu.userId(), ids.get(9))).hasMessageContaining("agora");
        users.save(new AppUser("sr-de-fora", encoder.encode("x-senha-123"), Role.PLAYER, false));
        assertThatThrownBy(() -> service.substitute("sr-de-fora", id, reserva, ids.get(9))).hasMessageContaining("pode trocar");
    }

    @Test
    void encerrarAntesGuardaOPlacarEBloqueiaNovasAcoes() {
        String creator = "sr-fecha";
        actor = creator;
        List<Long> ids = createTenPlayers(creator);
        Long id = service.create(creator, 5, ids).id();
        win(id, "A");
        win(id, "B");
        users.save(new AppUser("sr-xereta", encoder.encode("x-senha-123"), Role.PLAYER, false));
        assertThatThrownBy(() -> service.finish("sr-xereta", id)).hasMessageContaining("pode encerrar");
        var d = service.finish(creator, id);
        assertThat(d.status()).isEqualTo("ENCERRADA_ANTES");
        assertThat(d.winsA()).isEqualTo(1);
        assertThat(d.winsB()).isEqualTo(1);
        assertThat(d.games()).hasSize(2);
        assertThatThrownBy(() -> win(id, "A")).hasMessageContaining("acabou");
        assertThatThrownBy(() -> service.finish(creator, id)).hasMessageContaining("acabou");
    }

    @Test
    void correcaoDoAdminReabreEEncerraASerie() {
        String creator = "sr-corrige";
        actor = creator;
        List<Long> ids = createTenPlayers(creator);
        users.save(new AppUser("sr-admin", encoder.encode("x-senha-123"), Role.ADMIN, false));
        Long id = service.create(creator, 3, ids).id();
        win(id, "A");
        win(id, "B");
        win(id, "A"); // A 2 x 1 B: encerrada
        assertThat(service.get(creator, id).status()).isEqualTo("ENCERRADA");
        var lines = service.get(creator, id).games().get(2).players().stream()
                .map(p -> new SeriesService.PlayerLine(p.userId(), p.champion(), p.kills(), p.deaths(), p.assists(), p.cs(), p.level()))
                .toList();

        assertThatThrownBy(() -> service.deleteGame(creator, id, 3)).hasMessageContaining("admin");

        // apaga o jogo 3: volta para 1 x 1 e a série reabre
        var reopened = service.deleteGame("sr-admin", id, 3);
        assertThat(reopened.status()).isEqualTo("ABERTA");
        assertThat(reopened.winsA()).isEqualTo(1);
        assertThat(reopened.winsB()).isEqualTo(1);

        // lança de novo e depois troca o vencedor do jogo 2: A 2 x 0 B, encerrada
        win(id, "B"); // B 2 x 1: encerrada
        assertThat(service.get(creator, id).status()).isEqualTo("ENCERRADA");
        var fixed = service.editGame("sr-admin", id, 2, "A", 1500, lines);
        assertThat(fixed.winsA()).isEqualTo(2);
        assertThat(fixed.winsB()).isEqualTo(1);
        assertThat(fixed.status()).isEqualTo("ENCERRADA");
        var back = service.editGame("sr-admin", id, 1, "B", null, lines);
        assertThat(back.winsB()).isEqualTo(2);
        assertThat(back.winsA()).isEqualTo(1);
        // jogo com jogador fora da série é recusado
        var bad = new ArrayList<>(lines);
        bad.set(0, new SeriesService.PlayerLine(999999L, "Ashe", 1, 1, 1, null, null));
        assertThatThrownBy(() -> service.editGame("sr-admin", id, 1, "A", null, bad)).hasMessageContaining("10 jogadores");
    }

    @Test
    void soAdminExcluiSerieEncerradaComOsFilhos() {
        String creator = "sr-apaga";
        actor = creator;
        List<Long> ids = createTenPlayers(creator);
        users.save(new AppUser("sr-apaga-admin", encoder.encode("x-senha-123"), Role.ADMIN, false));
        Long id = service.create(creator, 3, ids).id();
        win(id, "A");
        Long other = service.create(creator, 3, ids).id();
        win(other, "B");

        assertThatThrownBy(() -> service.delete("sr-apaga-admin", id))
                .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);
        win(id, "A");
        assertThatThrownBy(() -> service.delete(creator, id))
                .hasFieldOrPropertyWithValue("status", HttpStatus.FORBIDDEN);
        service.delete("sr-apaga-admin", id);

        assertThat(service.list()).extracting(s -> s.id()).contains(other).doesNotContain(id);
        assertThat(service.get(creator, other).winsB()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from series_games where series_id = ?", Long.class, id)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from series_players where series_id = ?", Long.class, id)).isZero();
        assertThatThrownBy(() -> service.delete("sr-apaga-admin", id))
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
    }

    private Series win(Long seriesId, String winner) {
        var d = service.get(actor, seriesId);
        var lines = new ArrayList<SeriesService.PlayerLine>();
        for (var m : d.teamA()) lines.add(new SeriesService.PlayerLine(m.userId(), "Ashe", 5, 3, 7, null, null));
        for (var m : d.teamB()) lines.add(new SeriesService.PlayerLine(m.userId(), "Lux", 2, 6, 4, 120, 14));
        return service.registerGame(seriesId, winner, 1500, SeriesGame.Source.MANUAL, null, lines);
    }

    private List<Long> createTenPlayers(String first) {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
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
