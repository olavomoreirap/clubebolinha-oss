package br.com.clubebolinha.arena;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Augments da Arena pelo CommunityDragon. Junta duas listas em pt_br (cdragon/arena e cherry-augments, que é a
 * completa), com en_us para o que ainda faltar. Guarda só id, nome, URLs dos ícones e raridade; a imagem em si o
 * navegador busca direto. Cache de algumas horas; se uma lista cair, usa a outra; se as duas caírem, usa o último
 * catálogo bom (ou vazio). Nos dois casos tenta de novo em 5 minutos, sem quebrar nada.
 */
@Component
public class ArenaAugments {

    private static final Logger log = LoggerFactory.getLogger(ArenaAugments.class);
    private static final Duration RETRY_AFTER_FAILURE = Duration.ofMinutes(5);

    private static final String ARENA_LIST = "/cdragon/arena/pt_br.json";
    private static final String CHERRY_LIST = "/plugins/rcp-be-lol-game-data/global/pt_br/v1/cherry-augments.json";
    private static final String CHERRY_ASSETS = "/lol-game-data/assets/";

    /** Raridade do catálogo: 0, 1, 2 e 4 (cdragon/arena) ou kSilver, kGold... (cherry-augments). */
    public enum Rarity {
        PRATA, OURO, PRISMATICO, ESPECIAL;

        private static Rarity of(JsonNode code) {
            return switch (code.isNumber() || code.isString() ? code.asString() : "") {
                case "0", "kSilver" -> PRATA;
                case "1", "kGold" -> OURO;
                case "2", "kPrismatic" -> PRISMATICO;
                case "4", "kEventChoice" -> ESPECIAL;
                default -> null;
            };
        }
    }

    /**
     * icon = URL pronta do PNG grande (ou do pequeno, se só houver ele); iconSmall = reserva para quando o grande
     * falhar no navegador. Nulos = o catálogo não trouxe. rarity nula = desconhecida.
     */
    public record Augment(String name, String icon, String iconSmall, Rarity rarity) {

        /** Fica com o que já tem e completa os buracos com a outra lista. */
        private Augment fill(Augment other) {
            return new Augment(name != null ? name : other.name, icon != null ? icon : other.icon,
                    iconSmall != null ? iconSmall : other.iconSmall, rarity != null ? rarity : other.rarity);
        }
    }

    private final CommunityDragonProperties props;
    private final RestClient http;
    private final JsonMapper json = JsonMapper.builder().build();
    private Map<Integer, Augment> cached = Map.of();
    private Instant validUntil = Instant.MIN;

    public ArenaAugments(CommunityDragonProperties props) {
        this.props = props;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(props.timeout()).build());
        factory.setReadTimeout(props.timeout());
        this.http = RestClient.builder().baseUrl(props.url()).requestFactory(factory).build();
    }

    public synchronized Map<Integer, Augment> catalog() {
        if (!props.enabled()) {
            return Map.of();
        }
        Instant now = Instant.now();
        if (now.isBefore(validUntil)) {
            return cached;
        }
        try {
            Map<Integer, Augment> out = new HashMap<>();
            boolean complete = load(out);
            if (!complete) {
                cached.forEach(out::putIfAbsent); // lista fora do ar não apaga o que já se sabia
            }
            cached = Map.copyOf(out);
            validUntil = now.plus(complete ? props.cacheTtl() : RETRY_AFTER_FAILURE);
        } catch (RuntimeException e) {
            log.warn("CommunityDragon indisponível ({}); seguindo com o último catálogo.", e.getMessage());
            validUntil = now.plus(RETRY_AFTER_FAILURE);
        }
        return cached;
    }

    /** true se as duas listas em pt_br responderam. */
    private boolean load(Map<Integer, Augment> out) {
        boolean arena = add(ARENA_LIST, out);
        boolean cherry = add(CHERRY_LIST, out);
        add("/cdragon/arena/en_us.json", out); // só entra o que o pt_br não tem
        if (out.isEmpty()) {
            throw new IllegalStateException("catálogo de augments vazio");
        }
        return arena && cherry;
    }

    private boolean add(String path, Map<Integer, Augment> out) {
        try {
            parse(get(path), out);
            return true;
        } catch (RuntimeException e) {
            log.warn("Lista de augments {} indisponível: {}", path, e.getMessage());
            return false;
        }
    }

    /** Aceita {"augments":[...]} ou a lista direto, com os campos de qualquer um dos dois catálogos. */
    void parse(String body, Map<Integer, Augment> out) {
        JsonNode root = json.readTree(body);
        JsonNode list = root.isArray() ? root : root.path("augments");
        for (JsonNode a : list) {
            if (!a.path("id").isNumber()) {
                continue;
            }
            // o grande é o colorido; o pequeno (só um desenho branco) fica de reserva
            String large = iconUrl(a, "iconLarge", "augmentLargeIconPath");
            String small = iconUrl(a, "iconSmall", "augmentSmallIconPath");
            Augment augment = new Augment(text(a, "name", "nameTRA"), large != null ? large : small, small,
                    Rarity.of(a.path("rarity")));
            out.merge(a.path("id").asInt(), augment, Augment::fill);
        }
    }

    /** "assets/..." (cdragon/arena) ou "/lol-game-data/assets/ASSETS/..." (cherry), sempre em /game/ minúsculo. */
    private String iconUrl(JsonNode a, String arenaField, String cherryField) {
        String path = text(a, arenaField, cherryField);
        if (path == null) {
            return null;
        }
        path = path.toLowerCase(Locale.ROOT);
        if (path.startsWith(CHERRY_ASSETS)) {
            path = path.substring(CHERRY_ASSETS.length());
        }
        return props.url() + "/game/" + path;
    }

    private static String text(JsonNode a, String field, String other) {
        for (String f : new String[] {field, other}) {
            JsonNode v = a.path(f);
            if (v.isString() && !v.asString().isBlank()) {
                return v.asString();
            }
        }
        return null;
    }

    private String get(String path) {
        String body = http.get().uri(path).retrieve().body(String.class);
        if (body == null) {
            throw new IllegalStateException(path + " sem corpo");
        }
        return body;
    }
}
