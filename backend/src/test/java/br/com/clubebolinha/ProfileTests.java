package br.com.clubebolinha;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.clubebolinha.riot.RiotApiException;
import br.com.clubebolinha.riot.RiotClient;
import br.com.clubebolinha.riot.dto.AccountDto;
import br.com.clubebolinha.riot.dto.SummonerDto;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProfileTests {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @MockitoBean RiotClient riot;

    private RequestPostProcessor as(String name) {
        AppUser u = users.findByUsername(name)
                .orElseGet(() -> users.save(new AppUser(name, encoder.encode("x-senha-123"), Role.PLAYER, false)));
        return jwt().jwt(j -> j.subject(u.getUsername()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ACCOUNT_READY"));
    }

    private String body(String riotId) {
        return "{\"riotId\":\"" + riotId + "\"}";
    }

    @Test
    void vinculaRiotIdEMostraNaListaDeJogadores() throws Exception {
        when(riot.accountByRiotId("Poro", "BR1")).thenReturn(new AccountDto("puuid-poro", "Poro", "BR1"));
        mvc.perform(put("/api/profile/riot-id").with(as("p1")).contentType(MediaType.APPLICATION_JSON).content(body("Poro#BR1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gameName").value("Poro"))
                .andExpect(jsonPath("$.showInRanking").value(false));
        mvc.perform(get("/api/players").with(as("p1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.puuid=='puuid-poro')]").exists());
    }

    @Test
    void vincularGravaIconeENivelEFalhaDaRiotNaoQuebra() throws Exception {
        when(riot.accountByRiotId("Icone", "BR1")).thenReturn(new AccountDto("puuid-icone", "Icone", "BR1"));
        when(riot.summonerByPuuid("puuid-icone")).thenReturn(new SummonerDto(4568, 312L));
        mvc.perform(put("/api/profile/riot-id").with(as("p5")).contentType(MediaType.APPLICATION_JSON).content(body("Icone#BR1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileIconId").value(4568))
                .andExpect(jsonPath("$.summonerLevel").value(312));
        mvc.perform(get("/api/players").with(as("p5")))
                .andExpect(jsonPath("$[?(@.puuid=='puuid-icone')].profileIconId").value(4568));

        // a Riot cai (429) na próxima atualização: o perfil abre normal e fica o ícone antigo
        when(riot.summonerByPuuid("puuid-icone")).thenThrow(new RiotApiException(HttpStatus.TOO_MANY_REQUESTS, "x"));
        mvc.perform(get("/api/profile").with(as("p5")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileIconId").value(4568));

        // vincular com a Riot do summoner fora do ar também funciona (só fica sem ícone)
        when(riot.accountByRiotId("Semicone", "BR1")).thenReturn(new AccountDto("puuid-semicone", "Semicone", "BR1"));
        when(riot.summonerByPuuid("puuid-semicone")).thenThrow(new RiotApiException(HttpStatus.BAD_GATEWAY, "x"));
        mvc.perform(put("/api/profile/riot-id").with(as("p6")).contentType(MediaType.APPLICATION_JSON).content(body("Semicone#BR1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gameName").value("Semicone"))
                .andExpect(jsonPath("$.profileIconId").doesNotExist());
    }

    @Test
    void errosClaros() throws Exception {
        mvc.perform(put("/api/profile/riot-id").with(as("p2")).contentType(MediaType.APPLICATION_JSON).content(body("semtag")))
                .andExpect(status().isBadRequest());
        when(riot.accountByRiotId("Fantasma", "0000")).thenThrow(new RiotApiException(HttpStatus.NOT_FOUND, "x"));
        mvc.perform(put("/api/profile/riot-id").with(as("p2")).contentType(MediaType.APPLICATION_JSON).content(body("Fantasma#0000")))
                .andExpect(status().isNotFound());
        when(riot.accountByRiotId("Caido", "BR1")).thenThrow(new RiotApiException(HttpStatus.BAD_GATEWAY, "x"));
        mvc.perform(put("/api/profile/riot-id").with(as("p2")).contentType(MediaType.APPLICATION_JSON).content(body("Caido#BR1")))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void riotIdJaUsadoPorOutraContaDaConflito() throws Exception {
        when(riot.accountByRiotId(any(), any())).thenReturn(new AccountDto("puuid-dup", "Dup", "BR1"));
        mvc.perform(put("/api/profile/riot-id").with(as("p3")).contentType(MediaType.APPLICATION_JSON).content(body("Dup#BR1")))
                .andExpect(status().isOk());
        mvc.perform(put("/api/profile/riot-id").with(as("p4")).contentType(MediaType.APPLICATION_JSON).content(body("Dup#BR1")))
                .andExpect(status().isConflict());
    }
}
