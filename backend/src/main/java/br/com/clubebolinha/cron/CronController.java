package br.com.clubebolinha.cron;

import br.com.clubebolinha.arena.ArenaCloseJob;
import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.profile.ProfileService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Tarefa diária chamada pelo cron da Vercel, que manda "Authorization: Bearer CRON_SECRET". */
@RestController
class CronController {

    private final ArenaCloseJob arena;
    private final ProfileService profiles;
    private final String secret;

    CronController(ArenaCloseJob arena, ProfileService profiles, @Value("${app.cron.secret}") String secret) {
        this.arena = arena;
        this.profiles = profiles;
        this.secret = secret;
    }

    @GetMapping("/api/internal/daily")
    Map<String, Integer> daily(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String auth) {
        if (secret.isBlank() || auth == null || !MessageDigest.isEqual(
                auth.getBytes(StandardCharsets.UTF_8), ("Bearer " + secret).getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Não autorizado.");
        }
        arena.closeExpired();
        return Map.of("iconesAtualizados", profiles.refreshAllStale());
    }
}
