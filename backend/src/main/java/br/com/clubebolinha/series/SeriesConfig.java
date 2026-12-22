package br.com.clubebolinha.series;

import java.security.SecureRandom;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class SeriesConfig {

    @Bean
    TeamDrawer teamDrawer() {
        return new TeamDrawer(new SecureRandom());
    }
}
