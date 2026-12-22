package br.com.clubebolinha;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.clubebolinha.auth.AuthProperties;
import br.com.clubebolinha.auth.LoginAttempts;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "app.cron.secret=segredo-do-cron-de-teste")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProducaoTests {

    @Autowired MockMvc mvc;
    @Autowired AuthProperties auth;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;

    @Test
    void cronExigeOSegredo() throws Exception {
        mvc.perform(get("/api/internal/daily")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/internal/daily").header("Authorization", "Bearer errado"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/internal/daily").header("Authorization", "Bearer segredo-do-cron-de-teste"))
                .andExpect(status().isOk());
    }

    @Test
    void bloqueioDeSenhaSobreviveAoReinicio() {
        LoginAttempts antes = new LoginAttempts(auth, jdbc, clock);
        for (int i = 0; i < auth.login().maxFailures(); i++) {
            antes.failure("reinicio");
        }
        assertThat(new LoginAttempts(auth, jdbc, clock).lockedMinutes("reinicio")).isPositive();
    }
}
