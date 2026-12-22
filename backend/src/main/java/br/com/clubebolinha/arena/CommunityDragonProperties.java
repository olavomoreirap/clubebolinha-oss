package br.com.clubebolinha.arena;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** CommunityDragon (nomes e ícones dos augments da Arena). enabled=false deixa o catálogo vazio (testes). */
@ConfigurationProperties(prefix = "cdragon")
public record CommunityDragonProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("https://raw.communitydragon.org/latest") String url,
        @DefaultValue("12h") Duration cacheTtl,
        @DefaultValue("8s") Duration timeout) {
}
