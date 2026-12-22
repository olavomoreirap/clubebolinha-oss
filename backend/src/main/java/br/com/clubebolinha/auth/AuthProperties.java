package br.com.clubebolinha.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app")
public record AuthProperties(Jwt jwt, Admin admin, Login login) {

    public record Jwt(@DefaultValue("") String secret, @DefaultValue("12h") Duration ttl) {
    }

    public record Admin(@DefaultValue("") String username, @DefaultValue("") String initialPassword) {
    }

    public record Login(@DefaultValue("5") int maxFailures, @DefaultValue("15m") Duration lockDuration) {
    }
}
