package br.com.clubebolinha.riot;

import br.com.clubebolinha.riot.dto.AccountDto;
import br.com.clubebolinha.riot.dto.MatchDto;
import br.com.clubebolinha.riot.dto.SummonerDto;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/** Cliente da Riot: só account-v1 (por Riot ID) e match-v5 (ids por puuid e detalhe). */
@Component
public class RiotClient {

    private final RestClient http;
    private final RestClient platform;
    private final int maxAttempts;
    private final boolean hasKey;

    public RiotClient(RiotProperties props) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(props.timeout()).build());
        factory.setReadTimeout(props.timeout());
        this.http = RestClient.builder()
                .baseUrl(props.regionalUrl())
                .requestFactory(factory)
                .defaultHeader("X-Riot-Token", props.apiKey())
                .build();
        // summoner-v4 mora no host da plataforma (br1), diferente do regional (americas) de account e match
        this.platform = RestClient.builder()
                .baseUrl(props.platformUrl())
                .requestFactory(factory)
                .defaultHeader("X-Riot-Token", props.apiKey())
                .build();
        this.maxAttempts = Math.max(1, props.maxAttempts());
        this.hasKey = !props.apiKey().isBlank();
    }

    /** account-v1: Riot ID (gameName#tagLine) -> puuid. */
    public AccountDto accountByRiotId(String gameName, String tagLine) {
        return call("conta Riot", () -> http.get()
                .uri("/riot/account/v1/accounts/by-riot-id/{gameName}/{tagLine}", gameName, tagLine)
                .retrieve().body(AccountDto.class));
    }

    /** match-v5: ids das partidas do jogador. Tempos em epoch segundos; nulos são ignorados. */
    public List<String> matchIds(String puuid, Long startTime, Long endTime, Integer queue, int start, int count) {
        return call("lista de partidas", () -> http.get()
                .uri(b -> b.path("/lol/match/v5/matches/by-puuid/{puuid}/ids")
                        .queryParam("start", start)
                        .queryParam("count", count)
                        .queryParamIfPresent("startTime", java.util.Optional.ofNullable(startTime))
                        .queryParamIfPresent("endTime", java.util.Optional.ofNullable(endTime))
                        .queryParamIfPresent("queue", java.util.Optional.ofNullable(queue))
                        .build(puuid))
                .retrieve().body(new ParameterizedTypeReference<List<String>>() {}));
    }

    /** summoner-v4 (host da plataforma): ícone e nível de invocador por puuid. */
    public SummonerDto summonerByPuuid(String puuid) {
        return call("invocador", () -> platform.get()
                .uri("/lol/summoner/v4/summoners/by-puuid/{puuid}", puuid)
                .retrieve().body(SummonerDto.class));
    }

    /** match-v5: detalhe de uma partida. */
    public MatchDto match(String matchId) {
        return call("partida", () -> http.get()
                .uri("/lol/match/v5/matches/{matchId}", matchId)
                .retrieve().body(MatchDto.class));
    }

    private <T> T call(String what, Supplier<T> request) {
        if (!hasKey) {
            throw new RiotApiException(HttpStatus.SERVICE_UNAVAILABLE, "RIOT_API_KEY não configurada.");
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return request.get();
            } catch (HttpClientErrorException e) {
                throw translate(what, e);
            } catch (HttpServerErrorException | ResourceAccessException e) {
                if (attempt >= maxAttempts) {
                    throw new RiotApiException(HttpStatus.BAD_GATEWAY, "A Riot não respondeu (" + what + ").", e);
                }
                pause(attempt);
            }
        }
    }

    private RiotApiException translate(String what, HttpClientErrorException e) {
        int code = e.getStatusCode().value();
        return switch (code) {
            case 404 -> new RiotApiException(HttpStatus.NOT_FOUND, "Não encontrado na Riot: " + what + ".", e);
            case 401, 403 -> new RiotApiException(HttpStatus.BAD_GATEWAY, "Chave da Riot inválida ou expirada.", e);
            case 429 -> new RiotApiException(HttpStatus.TOO_MANY_REQUESTS, "Limite da Riot atingido. Tente em instantes.", e,
                    retryAfter(e));
            default -> new RiotApiException(HttpStatus.BAD_GATEWAY, "Erro na Riot (" + code + ") em " + what + ".", e);
        };
    }

    /** Retry-After do 429 em segundos (a Riot só manda segundos); ausente ou torto = null. */
    private static java.time.Duration retryAfter(HttpClientErrorException e) {
        String v = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
        try {
            return v == null ? null : java.time.Duration.ofSeconds(Math.max(0, Long.parseLong(v.trim())));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void pause(int attempt) {
        try {
            Thread.sleep(500L * attempt);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new RiotApiException(HttpStatus.BAD_GATEWAY, "Consulta à Riot interrompida.", ie);
        }
    }
}
