package br.com.clubebolinha;

import br.com.clubebolinha.arena.CommunityDragonProperties;
import br.com.clubebolinha.ddragon.DataDragonProperties;
import br.com.clubebolinha.auth.AuthProperties;
import br.com.clubebolinha.riot.RiotProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
@EnableConfigurationProperties({RiotProperties.class, AuthProperties.class, DataDragonProperties.class,
        CommunityDragonProperties.class})
public class ClubeBolinhaApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClubeBolinhaApplication.class, args);
    }
}
