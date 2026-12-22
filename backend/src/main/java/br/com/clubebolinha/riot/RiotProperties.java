package br.com.clubebolinha.riot;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "riot")
public record RiotProperties(
        @DefaultValue("") String apiKey,
        @DefaultValue("https://americas.api.riotgames.com") String regionalUrl,
        @DefaultValue("https://br1.api.riotgames.com") String platformUrl,
        @DefaultValue("10s") Duration timeout,
        @DefaultValue("3") int maxAttempts) {
}
