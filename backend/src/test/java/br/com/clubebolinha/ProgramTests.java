package br.com.clubebolinha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.clubebolinha.profile.Profile;
import br.com.clubebolinha.profile.ProfileRepository;
import br.com.clubebolinha.programinha.ProgramKeyService;
import br.com.clubebolinha.series.SeriesService;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Ingestão do programinha com a captura real da Live Client (Riot IDs trocados por fictícios). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProgramTests {

    @Autowired MockMvc mvc;
    @Autowired SeriesService series;
    @Autowired ProgramKeyService keys;
    @Autowired UserRepository users;
    @Autowired ProfileRepository profiles;
    @Autowired PasswordEncoder encoder;

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void capturaRealViraJogoComVencedorCertoESemDuplicar() throws Exception {
        // Fulano#BR1 é o activePlayer da captura (perdeu: Result = Lose).
        List<String> names = List.of("Fulano", "Ciclano", "Beltrano", "Zeca", "Tonho", "Juca", "Lalo", "Mito", "Nando", "Olga");
        List<Long> ids = new ArrayList<>();
        for (String n : names) {
            ids.add(player("pg-" + n.toLowerCase(), n, "BR1"));
        }
        var d = series.create("pg-fulano", 3, ids);
        List<String> teamA = d.teamA().stream().map(m -> m.gameName()).toList();
        List<String> teamB = d.teamB().stream().map(m -> m.gameName()).toList();
        String senderTeam = teamA.contains("Fulano") ? "A" : "B";
        String expectedWinner = senderTeam.equals("A") ? "B" : "A";

        // ORDER = time B e CHAOS = time A, para provar que ORDER não é fixo como A.
        String body = capture(UUID.randomUUID().toString(), "Fulano", null, teamB, teamA, "KIWI");

        // chave de outro jogador mandando a captura do Fulano: recusa
        String otherKey = keys.generate("pg-olga").key();
        send(otherKey, body).andExpect(status().isForbidden());

        String key = keys.generate("pg-fulano").key();
        send(key, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.gameNumber").value(1))
                .andExpect(jsonPath("$.winner").value(expectedWinner))
                .andExpect(jsonPath("$.duplicate").value(false));

        var after = series.get("pg-fulano", d.id());
        var game = after.games().get(0);
        assertThat(game.source()).isEqualTo("PROGRAMINHA");
        assertThat(game.durationSeconds()).isEqualTo(493);
        assertThat(game.createdByName()).isEqualTo("pg-fulano");
        var fulano = game.players().stream().filter(p -> p.name().equals("pg-fulano")).findFirst().orElseThrow();
        assertThat(fulano.champion()).isEqualTo("Kai'Sa");
        assertThat(fulano.cs()).isEqualTo(30);
        assertThat(fulano.level()).isEqualTo(10);
        assertThat(fulano.team()).isEqualTo(senderTeam);

        // build: ids por slot do jogador certo (Fulano tem os itens reais da captura; Ciclano tem os dele)
        assertThat(fulano.championId()).isEqualTo("Kaisa");
        assertThat(fulano.items()).hasSize(7).containsExactly(new SeriesService.ItemView(3124, 1),
                new SeriesService.ItemView(3006, 1), null, null, null, null, new SeriesService.ItemView(220013, 2));
        var ciclano = game.players().stream().filter(p -> p.name().equals("pg-ciclano")).findFirst().orElseThrow();
        assertThat(ciclano.championId()).isEqualTo("Ahri");
        assertThat(ciclano.items()).containsExactly(new SeriesService.ItemView(3101, 1), null, null,
                new SeriesService.ItemView(3201, 1), null, null, null);

        // mesmo envio de novo: devolve o jogo que já existe
        send(key, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.gameNumber").value(1))
                .andExpect(jsonPath("$.duplicate").value(true));

        // o mesmo jogo mandado pelo programinha de alguém do outro time (Win), com outro UUID: também não duplica
        String rival = (senderTeam.equals("A") ? teamB : teamA).get(0);
        String rivalBody = capture(UUID.randomUUID().toString(), rival, "Win", teamB, teamA, "KIWI");
        send(keys.generate("pg-" + rival.toLowerCase()).key(), rivalBody).andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));
        assertThat(series.get("pg-fulano", d.id()).games()).hasSize(1);

        // corrigir o placar (admin) não apaga a build de quem manteve o campeão
        var lines = game.players().stream().map(p -> new SeriesService.PlayerLine(p.userId(), p.champion(), p.kills(),
                p.deaths(), p.assists() + 1, p.cs(), p.level())).toList();
        var edited = series.editGame("admin", d.id(), 1, expectedWinner, 493, lines).games().get(0);
        var fulanoDepois = edited.players().stream().filter(p -> p.name().equals("pg-fulano")).findFirst().orElseThrow();
        assertThat(fulanoDepois.assists()).isEqualTo(fulano.assists() + 1);
        assertThat(fulanoDepois.items()).isEqualTo(fulano.items());
    }

    @Test
    void chaveSeparadaDoJwtRevogavelEValidaOEnvio() throws Exception {
        users.save(new AppUser("pg-chave", encoder.encode("senha-da-chave-1"), Role.PLAYER, false));
        String jwt = login("pg-chave", "senha-da-chave-1");
        String body = capture(UUID.randomUUID().toString(), "Fulano", null, List.of(), List.of(), "CLASSIC");

        mvc.perform(get("/api/profile/programinha-key").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        String first = readJson(mvc.perform(post("/api/profile/programinha-key").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.key");
        assertThat(first).startsWith("cbp_").hasSizeGreaterThan(40);

        // sem chave, chave errada ou só o JWT: 401
        mvc.perform(post("/api/ingest/game").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        send("cbp_chave-que-nao-existe", body).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ingest/game").header("Authorization", "Bearer " + jwt)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());

        // chave certa, mas o jogo não é ARAM Mayhem
        send(first, body).andExpect(status().isBadRequest());
        // corpo acima de 1 MB
        send(first, "{\"x\":\"" + "a".repeat(1024 * 1024) + "\"}").andExpect(status().is(413));

        // gerar de novo invalida a anterior; revogar invalida a atual
        String second = keys.generate("pg-chave").key();
        send(first, body).andExpect(status().isUnauthorized());
        send(second, body).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/profile/programinha-key").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isNoContent());
        send(second, body).andExpect(status().isUnauthorized());
    }

    private ResultActions send(String key, String body) throws Exception {
        return mvc.perform(post("/api/ingest/game").header("X-Programinha-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /**
     * Monta o envio a partir da fixture (captura real com 10 jogadores fictícios). Os times da série são sorteados,
     * então o teste só ajusta o lado (ORDER/CHAOS) de cada jogador e quem é o activePlayer. result null = usa o
     * Result do GameEnd da captura.
     */
    private String capture(String submissionId, String sender, String result, List<String> order, List<String> chaos,
                           String mode) throws Exception {
        ObjectNode data;
        try (InputStream in = getClass().getResourceAsStream("/liveclient/ultimo-anonimo.json")) {
            data = (ObjectNode) json.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        ObjectNode active = (ObjectNode) data.path("activePlayer");
        setRiot(active, sender, "BR1");
        ((ObjectNode) data.path("gameData")).put("gameMode", mode);
        for (var p : data.path("allPlayers")) {
            String name = p.path("riotIdGameName").asString();
            if (order.contains(name)) {
                ((ObjectNode) p).put("team", "ORDER");
            } else if (chaos.contains(name)) {
                ((ObjectNode) p).put("team", "CHAOS");
            }
        }
        ObjectNode root = json.createObjectNode();
        root.put("submissionId", submissionId);
        if (result != null) {
            root.put("result", result);
        }
        root.set("allgamedata", data);
        return json.writeValueAsString(root);
    }

    private static void setRiot(ObjectNode p, String name, String tag) {
        p.put("riotIdGameName", name);
        p.put("riotIdTagLine", tag);
        p.put("riotId", name + "#" + tag);
        p.put("summonerName", name + "#" + tag);
    }

    private Long player(String username, String gameName, String tag) {
        AppUser u = users.save(new AppUser(username, encoder.encode("x-senha-123"), Role.PLAYER, false));
        Profile p = new Profile(u.getId());
        p.linkRiot("puuid-" + username, gameName, tag);
        profiles.save(p);
        return u.getId();
    }

    private String login(String user, String pass) throws Exception {
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + user + "\",\"password\":\"" + pass + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return readJson(res, "$.token");
    }

    private static String readJson(String body, String path) {
        return com.jayway.jsonpath.JsonPath.read(body, path);
    }
}
