package br.com.clubebolinha.ddragon;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Data Dragon (nomes e ids de campeões e itens da Riot). enabled=false deixa o catálogo sempre vazio (testes). */
@ConfigurationProperties(prefix = "ddragon")
public record DataDragonProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("https://ddragon.leagueoflegends.com") String url,
        @DefaultValue("6h") Duration cacheTtl,
        @DefaultValue("5s") Duration timeout) {
}
