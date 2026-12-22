package br.com.clubebolinha.arena;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ArenaAugmentsTests {

    private final ArenaAugments augments = new ArenaAugments(
            new CommunityDragonProperties(false, "https://cdragon.test", Duration.ofHours(1), Duration.ofSeconds(1)));

    @Test
    void leRaridadeEPrefereOIconeGrande() {
        Map<Integer, ArenaAugments.Augment> out = new HashMap<>();
        augments.parse("""
                {"augments":[
                 {"id":1,"name":"a","rarity":0,"iconLarge":"Assets/A_large.png","iconSmall":"Assets/A_small.png"},
                 {"id":2,"name":"b","rarity":1,"iconSmall":"Assets/B_small.png"},
                 {"id":3,"name":"c","rarity":2,"iconLarge":"","iconSmall":"Assets/C_small.png"},
                 {"id":4,"name":"d","rarity":4},
                 {"id":5,"name":"e","rarity":9},
                 {"id":6,"name":"f"}
                ]}""", out);

        assertThat(out.get(1).rarity()).isEqualTo(ArenaAugments.Rarity.PRATA);
        assertThat(out.get(2).rarity()).isEqualTo(ArenaAugments.Rarity.OURO);
        assertThat(out.get(3).rarity()).isEqualTo(ArenaAugments.Rarity.PRISMATICO);
        assertThat(out.get(4).rarity()).isEqualTo(ArenaAugments.Rarity.ESPECIAL);
        assertThat(out.get(5).rarity()).isNull();
        assertThat(out.get(6).rarity()).isNull();
        assertThat(out.get(1).icon()).isEqualTo("https://cdragon.test/game/assets/a_large.png");
        assertThat(out.get(2).icon()).isEqualTo("https://cdragon.test/game/assets/b_small.png");
        assertThat(out.get(3).icon()).isEqualTo("https://cdragon.test/game/assets/c_small.png");
        assertThat(out.get(4).icon()).isNull();
        assertThat(out.get(1).iconSmall()).isEqualTo("https://cdragon.test/game/assets/a_small.png");
    }

    private static final String ARENA = """
            {"augments":[{"id":1,"name":"Da arena","rarity":0,"iconLarge":"assets/a_large.png"}]}""";
    private static final String CHERRY = """
            [{"id":1,"nameTRA":"Da cherry","rarity":"kGold",
              "augmentSmallIconPath":"/lol-game-data/assets/ASSETS/UX/A_small.png"},
             {"id":8,"nameTRA":"Só na nova","rarity":"kPrismatic",
              "augmentLargeIconPath":"/lol-game-data/assets/ASSETS/UX/B_large.png",
              "augmentSmallIconPath":"/lol-game-data/assets/ASSETS/UX/B_small.png"}]""";

    @Test
    void completaComAListaNova() throws IOException {
        try (var cdragon = new FakeCdragon(ARENA, CHERRY)) {
            var catalog = cdragon.augments().catalog();

            var novo = catalog.get(8);
            assertThat(novo.name()).isEqualTo("Só na nova");
            assertThat(novo.rarity()).isEqualTo(ArenaAugments.Rarity.PRISMATICO);
            assertThat(novo.icon()).isEqualTo(cdragon.url + "/game/assets/ux/b_large.png");
            assertThat(novo.iconSmall()).isEqualTo(cdragon.url + "/game/assets/ux/b_small.png");
            // id nas duas: vale a arena, a cherry só completa o que faltava
            assertThat(catalog.get(1).name()).isEqualTo("Da arena");
            assertThat(catalog.get(1).rarity()).isEqualTo(ArenaAugments.Rarity.PRATA);
            assertThat(catalog.get(1).iconSmall()).isEqualTo(cdragon.url + "/game/assets/ux/a_small.png");
        }
    }

    @Test
    void comUmaListaForaDoArUsaAOutra() throws IOException {
        try (var cdragon = new FakeCdragon(null, CHERRY)) {
            assertThat(cdragon.augments().catalog()).containsOnlyKeys(1, 8);
        }
        try (var cdragon = new FakeCdragon(ARENA, null)) {
            assertThat(cdragon.augments().catalog()).containsOnlyKeys(1);
        }
    }

    /** CommunityDragon de mentira: lista nula (e o en_us) responde 404. */
    private static final class FakeCdragon implements AutoCloseable {

        private final HttpServer server;
        private final String url;

        private FakeCdragon(String arena, String cherry) throws IOException {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                String body = path.equals("/cdragon/arena/pt_br.json") ? arena
                        : path.endsWith("/cherry-augments.json") ? cherry : null;
                byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json"); // como o de verdade: UTF-8
                exchange.sendResponseHeaders(body == null ? 404 : 200, body == null ? -1 : bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            url = "http://127.0.0.1:" + server.getAddress().getPort();
        }

        private ArenaAugments augments() {
            return new ArenaAugments(
                    new CommunityDragonProperties(true, url, Duration.ofHours(1), Duration.ofSeconds(2)));
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
