package br.com.clubebolinha.discord;

import br.com.clubebolinha.arena.ArenaService;
import br.com.clubebolinha.profile.ProfileService;
import br.com.clubebolinha.series.SeriesService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Avisa o grupo no Discord quando sai um sorteio. Quem chama já gravou o sorteio (chamar depois do commit).
 * Nunca lança: falha no Discord não desfaz sorteio. O endereço do webhook é segredo e não vai para log nenhum.
 */
@Service
public class DiscordNotifier {

    private static final Logger log = LoggerFactory.getLogger(DiscordNotifier.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(3);
    /** Pontuação que o Discord pode ler como formatação, link ou marcação. */
    private static final Pattern MARKDOWN = Pattern.compile("[\\\\*_~`|>#\\-\\[\\]()<@:.]");

    private record Person(Long userId, String name) {
    }

    private record Team(String label, List<Person> people) {
    }

    private final URI webhook;
    private final String site;
    private final DiscordRoute route;
    private final ProfileService profiles;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    DiscordNotifier(@Value("${app.discord.webhook-url:}") String webhookUrl, @Value("${app.public-url}") String publicUrl,
                    DiscordRoute route, ProfileService profiles, ObjectMapper json) {
        this.webhook = accepted(webhookUrl);
        this.site = publicUrl.replaceAll("/+$", "");
        this.route = route;
        this.profiles = profiles;
        this.json = json;
    }

    /** Só https://discord.com/api/webhooks/...; qualquer outra coisa (ou vazio) desliga o aviso. */
    static URI accepted(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            URI u = URI.create(value);
            if ("https".equals(u.getScheme()) && "discord.com".equals(u.getRawAuthority())
                    && u.getPath().startsWith("/api/webhooks/") && u.normalize().equals(u)) {
                return u;
            }
        } catch (IllegalArgumentException e) {
            // cai no aviso abaixo, sem repetir o valor
        }
        log.warn("DISCORD_WEBHOOK_URL ignorada: precisa começar com https://discord.com/api/webhooks/");
        return null;
    }

    public void series(SeriesService.Detail s) {
        post("Nova série · MD" + s.format(), "/series/" + s.id(), List.of(
                new Team("Time A", s.teamA().stream().map(m -> new Person(m.userId(), m.name())).toList()),
                new Team("Time B", s.teamB().stream().map(m -> new Person(m.userId(), m.name())).toList())));
    }

    /** A rodada mais nova da noite (1 quando a noite acabou de ser criada). */
    public void arenaRound(ArenaService.Detail night) {
        ArenaService.RoundView round = night.rounds().stream()
                .max(java.util.Comparator.comparingInt(ArenaService.RoundView::number)).orElseThrow();
        post("Arena · rodada " + round.number(), "/arena/" + night.id(), round.teams().stream()
                .map(t -> new Team("Time " + t.number(),
                        t.members().stream().map(m -> new Person(m.userId(), m.name())).toList()))
                .toList());
    }

    private void post(String title, String path, List<Team> teams) {
        if (webhook == null) {
            return;
        }
        try {
            Map<Long, String> discordIds = profiles.discordIds();
            List<String> mentioned = new ArrayList<>();
            StringBuilder text = new StringBuilder("## [").append(title).append("](<").append(site).append(path).append(">)");
            for (Team team : teams) {
                text.append("\n**").append(team.label()).append(":** ").append(team.people().stream().map(p -> {
                    String id = discordIds.get(p.userId());
                    if (id == null) {
                        return MARKDOWN.matcher(p.name()).replaceAll("\\\\$0");
                    }
                    mentioned.add(id);
                    return "<@" + id + ">";
                }).collect(Collectors.joining(", ")));
            }
            String body = json.writeValueAsString(Map.of(
                    "content", text.toString(),
                    "flags", 4, // sem prévia de link
                    "allowed_mentions", Map.of("parse", List.of(), "users", mentioned)));
            send(body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // só o tipo: a mensagem de um erro de rede pode trazer o endereço do webhook
            log.warn("Aviso no Discord falhou ({})", e.getClass().getSimpleName());
        }
    }

    private void send(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(route.route(webhook))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        var pending = http.sendAsync(request, HttpResponse.BodyHandlers.discarding());
        try {
            int status = pending.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS).statusCode();
            if (status / 100 != 2) {
                log.warn("Aviso no Discord falhou (HTTP {})", status);
            }
        } finally {
            pending.cancel(true);
        }
    }
}
