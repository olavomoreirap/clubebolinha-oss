package br.com.clubebolinha.ddragon;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
 * Catálogo do Data Dragon em pt_BR: versão atual (versions.json), nomes dos campeões por id e nomes dos itens.
 * Só ids e nomes: nenhuma imagem passa por aqui (o front monta a URL do ícone). Fica em cache por algumas horas;
 * se o Data Dragon cair, usa o último catálogo bom (ou um vazio) e tenta de novo em 5 minutos, sem quebrar nada.
 */
@Component
public class DataDragon {

    private static final Logger log = LoggerFactory.getLogger(DataDragon.class);
    private static final String RAW_PREFIX = "game_character_displayname_";
    private static final Duration RETRY_AFTER_FAILURE = Duration.ofMinutes(5);

    /** champions: id do champion.json (ex.: MonkeyKing) -> nome (Wukong). items: id numérico -> nome. */
    public record Catalog(String version, Map<String, String> champions, Map<String, String> items) {
        static final Catalog EMPTY = new Catalog(null, Map.of(), Map.of());
    }

    private final DataDragonProperties props;
    private final RestClient http;
    private final JsonMapper json = JsonMapper.builder().build();
    private Catalog cached = Catalog.EMPTY;
    private Instant validUntil = Instant.MIN;

    public DataDragon(DataDragonProperties props) {
        this.props = props;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(props.timeout()).build());
        factory.setReadTimeout(props.timeout());
        this.http = RestClient.builder().baseUrl(props.url()).requestFactory(factory).build();
    }

    public synchronized Catalog catalog() {
        if (!props.enabled()) {
            return Catalog.EMPTY;
        }
        Instant now = Instant.now();
        if (now.isBefore(validUntil)) {
            return cached;
        }
        try {
            cached = load();
            validUntil = now.plus(props.cacheTtl());
        } catch (RuntimeException e) {
            log.warn("Data Dragon indisponível ({}); seguindo com o último catálogo.", e.getMessage());
            validUntil = now.plus(RETRY_AFTER_FAILURE);
        }
        return cached;
    }

    private Catalog load() {
        JsonNode versions = json.readTree(get("/api/versions.json"));
        String version = versions.path(0).asString();
        if (version == null || version.isBlank()) {
            throw new IllegalStateException("versions.json vazio");
        }
        Map<String, String> champions = new LinkedHashMap<>();
        for (JsonNode c : json.readTree(get("/cdn/" + version + "/data/pt_BR/champion.json")).path("data")) {
            champions.put(c.path("id").asString(), c.path("name").asString());
        }
        Map<String, String> items = new HashMap<>();
        json.readTree(get("/cdn/" + version + "/data/pt_BR/item.json")).path("data")
                .properties().forEach(e -> items.put(e.getKey(), e.getValue().path("name").asString()));
        if (champions.isEmpty()) {
            throw new IllegalStateException("champion.json vazio");
        }
        return new Catalog(version, Map.copyOf(champions), Map.copyOf(items));
    }

    private String get(String path) {
        String body = http.get().uri(path).retrieve().body(String.class);
        if (body == null) {
            throw new IllegalStateException(path + " sem corpo");
        }
        return body;
    }

    /**
     * Id do champion.json para um campeão. Mayhem manda rawChampionName = game_character_displayname_Kaisa: tira o
     * prefixo e casa com o id (sem diferenciar maiúsculas); senão casa pelo nome exibido. Sem catálogo, o sufixo do
     * rawChampionName é o melhor palpite (é o próprio id). Nada casou: null (o front mostra o ícone genérico).
     */
    public String resolveChampion(String rawChampionName, String displayName) {
        Catalog c = catalog();
        String suffix = rawChampionName != null && rawChampionName.startsWith(RAW_PREFIX)
                ? rawChampionName.substring(RAW_PREFIX.length()) : null;
        if (c.champions().isEmpty()) {
            return suffix != null && !suffix.isBlank() ? suffix : null;
        }
        String byRaw = suffix == null ? null : match(c, suffix, false);
        return byRaw != null ? byRaw : match(c, displayName, true);
    }

    private static String match(Catalog c, String wanted, boolean byName) {
        String w = norm(wanted);
        if (w.isEmpty()) {
            return null;
        }
        for (var e : c.champions().entrySet()) {
            if (norm(e.getKey()).equals(w) || (byName && norm(e.getValue()).equals(w))) {
                return e.getKey();
            }
        }
        for (var e : c.champions().entrySet()) {
            if (norm(e.getValue()).equals(w)) {
                return e.getKey();
            }
        }
        return null;
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
