package br.com.clubebolinha.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.clubebolinha.profile.Profile;
import br.com.clubebolinha.profile.ProfileRepository;
import br.com.clubebolinha.profile.ProfileService;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** O Discord daqui é um servidor falso no próprio computador; o DiscordRoute é simulado, então nada sai para fora. */
@SpringBootTest(properties = {
        "app.discord.webhook-url=https://discord.com/api/webhooks/1/token-secreto-de-teste",
        "app.public-url=https://site.exemplo/"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class DiscordTests {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProfileRepository profiles;
    @Autowired ProfileService profileService;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    @MockitoBean DiscordRoute route;

    private HttpServer server;
    private final List<String> received = new CopyOnWriteArrayList<>();
    private volatile int answer = 204;
    private volatile long delayMs = 0;

    @BeforeEach
    void fakeDiscord() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", exchange -> {
            received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(answer, -1);
            exchange.close();
        });
        server.start();
        when(route.route(any())).thenReturn(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/falso"));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private AppUser account(String username, Role role) {
        return users.findByUsername(username)
                .orElseGet(() -> users.save(new AppUser(username, encoder.encode("x-senha-123"), role, false)));
    }

    private RequestPostProcessor as(AppUser u) {
        List<SimpleGrantedAuthority> roles = new ArrayList<>(List.of(new SimpleGrantedAuthority("ACCOUNT_READY")));
        if (u.getRole() == Role.ADMIN) {
            roles.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        return jwt().jwt(j -> j.subject(u.getUsername())).authorities(roles.toArray(SimpleGrantedAuthority[]::new));
    }

    /** Conta ativa com Riot ID, pronta para sorteio. */
    private AppUser player(String username, String nickname) {
        AppUser u = account(username, Role.PLAYER);
        Profile p = profiles.findById(u.getId()).orElseGet(() -> new Profile(u.getId()));
        p.setNickname(nickname);
        p.linkRiot("puuid-" + username, nickname == null ? username : "Nome", "BR1");
        profiles.save(p);
        return u;
    }

    private static String ids(List<AppUser> list) {
        return "{\"playerIds\":[" + String.join(",", list.stream().map(u -> u.getId().toString()).toList()) + "]}";
    }

    private JsonNode message(int i) {
        return json.readTree(received.get(i));
    }

    private static List<String> mentioned(JsonNode m) {
        List<String> out = new ArrayList<>();
        m.get("allowed_mentions").get("users").forEach(n -> out.add(n.asString()));
        return out.stream().sorted().toList();
    }

    private long postJson(String path, AppUser me, String body) throws Exception {
        String response = mvc.perform(post(path).with(as(me)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("id").asLong();
    }

    @Test
    void serieNovaPostaTimesEMarcaSoQuemTemId() throws Exception {
        List<AppUser> ten = new ArrayList<>();
        ten.add(player("dcs0", "@everyone"));
        ten.add(player("dcs1", "a_b*c"));
        for (int i = 2; i < 10; i++) {
            ten.add(player("dcs" + i, "Jog" + i));
        }
        profileService.setDiscordId(ten.get(2).getId(), "111111111111111112");
        profileService.setDiscordId(ten.get(3).getId(), "111111111111111113");
        profileService.setDiscordId(player("dcfora", "Fora").getId(), "999999999999999999"); // não foi sorteado

        long id = postJson("/api/series", ten.get(0), ids(ten));

        assertEquals(1, received.size());
        JsonNode m = message(0);
        String content = m.get("content").asString();
        assertTrue(content.startsWith("## [Nova série · MD5](<https://site.exemplo/series/" + id + ">)\n**Time A:** "), content);
        assertEquals(3, content.split("\n").length, content); // título e os dois times, nada mais
        assertFalse(content.contains("Abrir a noite"));
        assertTrue(content.contains("<@111111111111111112>") && content.contains("<@111111111111111113>"), content);
        assertFalse(content.contains("Jog2"));
        assertTrue(content.contains("Jog4"));
        assertTrue(content.contains("\\@everyone"), content);
        assertTrue(content.contains("a\\_b\\*c"), content);
        assertEquals(0, m.get("allowed_mentions").get("parse").size());
        assertEquals(List.of("111111111111111112", "111111111111111113"), mentioned(m));
        assertEquals(4, m.get("flags").asInt());
    }

    @Test
    void arenaPostaNaNoiteNovaENaRodadaSeguinteESoNelas() throws Exception {
        List<AppUser> five = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            five.add(player("dca" + i, "Arena" + i));
        }
        profileService.setDiscordId(five.get(1).getId(), "222222222222222221");
        AppUser creator = five.get(0);

        long id = postJson("/api/arena", creator, ids(five));
        assertEquals(1, received.size());
        String first = message(0).get("content").asString();
        assertTrue(first.startsWith("## [Arena · rodada 1](<https://site.exemplo/arena/" + id + ">)\n**Time 1:** "), first);
        assertEquals(List.of("222222222222222221"), mentioned(message(0)));

        // sorteio que falha (rodada ainda sem partida) não posta
        mvc.perform(post("/api/arena/" + id + "/rounds").with(as(creator))).andExpect(status().isConflict());
        mvc.perform(post("/api/arena/" + id + "/rounds/skip").with(as(creator))).andExpect(status().isOk());
        assertEquals(1, received.size());

        mvc.perform(post("/api/arena/" + id + "/rounds").with(as(creator))).andExpect(status().isOk());
        assertEquals(2, received.size());
        assertTrue(message(1).get("content").asString().startsWith("## [Arena · rodada 2]("));

        AppUser extra = player("dcaextra", "Extra");
        mvc.perform(post("/api/arena/" + id + "/substitute").with(as(creator)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"leavingId\":" + five.get(4).getId() + ",\"enteringId\":" + extra.getId() + "}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/arena/" + id + "/cancel").with(as(creator))).andExpect(status().isOk());
        assertEquals(2, received.size());
    }

    @Test
    void arenaDeQuatroPostaUmTimeDeUm() throws Exception {
        List<AppUser> four = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            four.add(player("dct" + i, "Solo" + i));
        }

        postJson("/api/arena", four.get(0), ids(four));

        String[] lines = message(0).get("content").asString().split("\n");
        assertEquals(3, lines.length);
        assertEquals(3, lines[1].split(", ").length, lines[1]);
        assertTrue(lines[2].startsWith("**Time 2:** Solo") && !lines[2].contains(","), lines[2]);
    }

    @Test
    void sorteioQueFalhaNaoPosta() throws Exception {
        AppUser me = player("dcf0", "Falha");
        mvc.perform(post("/api/series").with(as(me)).contentType(MediaType.APPLICATION_JSON).content(ids(List.of(me))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/arena").with(as(me)).contentType(MediaType.APPLICATION_JSON).content(ids(List.of(me))))
                .andExpect(status().isBadRequest());
        assertTrue(received.isEmpty());
    }

    @Test
    void discordComErroOuLentoNaoDerrubaOSorteioNemRepete(CapturedOutput output) throws Exception {
        List<AppUser> four = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            four.add(player("dce" + i, "Erro" + i));
        }
        for (int code : new int[] {500, 429}) {
            answer = code;
            received.clear();
            postJson("/api/arena", four.get(0), ids(four));
            assertEquals(1, received.size());
        }
        answer = 204;
        delayMs = 6000;
        received.clear();
        long start = System.nanoTime();
        postJson("/api/arena", four.get(0), ids(four));
        long tookMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(tookMs >= 2500 && tookMs < 5000, "demorou " + tookMs);
        assertEquals(1, received.size());

        assertTrue(output.getAll().contains("Aviso no Discord falhou (HTTP 429)"));
        assertFalse(output.getAll().contains("token-secreto-de-teste"));
    }

    @Test
    void semVariavelOuComEnderecoDeForaNaoPosta() {
        for (String bad : new String[] {"", "  ", "http://discord.com/api/webhooks/1/a", "https://discord.com.mal.io/api/webhooks/1/a",
                "https://x@discord.com/api/webhooks/1/a", "https://discord.com/api/webhooks/../users",
                "https://exemplo.com/api/webhooks/1/a", "não é endereço"}) {
            assertNull(DiscordNotifier.accepted(bad), bad);
        }
        DiscordRoute untouched = mock(DiscordRoute.class);
        DiscordNotifier off = new DiscordNotifier("", "https://site.exemplo", untouched, profileService, json);
        off.series(new br.com.clubebolinha.series.SeriesService.Detail(1L, 5, 3, "ABERTA", 1L, "x", null, 0, 0, false, false,
                false, false, false, List.of(), List.of(), List.of(), List.of(), null));
        verifyNoInteractions(untouched);
    }

    @Test
    void idDoDiscordValidaEhSoDoDonoEDoAdmin() throws Exception {
        AppUser me = player("dcp0", "Dono");
        AppUser other = player("dcp1", "Outro");
        AppUser admin = account("dcadm", Role.ADMIN);

        for (String bad : new String[] {"123", "1234567890123456a", "123456789012345678901"}) {
            mvc.perform(put("/api/profile/discord-id").with(as(me)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"discordId\":\"" + bad + "\"}")).andExpect(status().isBadRequest());
        }
        mvc.perform(put("/api/profile/discord-id").with(as(me)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"discordId\":\" 333333333333333333 \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.discordId").value("333333333333333333"));
        mvc.perform(put("/api/profile/discord-id").with(as(other)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"discordId\":\"333333333333333333\"}")).andExpect(status().isConflict());

        // não sai nas listas que todo mundo vê
        String players = mvc.perform(get("/api/players").with(as(other))).andReturn().getResponse().getContentAsString();
        assertFalse(players.contains("333333333333333333") || players.contains("discordId"));

        // jogador comum não usa a rota do admin nem vê a lista de contas
        mvc.perform(patch("/api/admin/users/" + me.getId() + "/discord").with(as(other))
                .contentType(MediaType.APPLICATION_JSON).content("{\"discordId\":\"\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").with(as(other))).andExpect(status().isForbidden());

        mvc.perform(get("/api/admin/users").with(as(admin)))
                .andExpect(jsonPath("$[?(@.username=='dcp0')].discordId").value("333333333333333333"));
        mvc.perform(patch("/api/admin/users/" + me.getId() + "/discord").with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"discordId\":\"\"}")).andExpect(status().isNoContent());
        mvc.perform(get("/api/profile").with(as(me))).andExpect(jsonPath("$.discordId").doesNotExist());
        mvc.perform(patch("/api/admin/users/999999/discord").with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{\"discordId\":\"\"}")).andExpect(status().isNotFound());
    }
}
