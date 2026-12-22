package br.com.clubebolinha.auth;

import br.com.clubebolinha.user.UserRepository;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** JWT assinado e lido pelo suporte do Spring Security (HS256, segredo em JWT_SECRET). */
@Configuration
public class JwtConfig {

    /** Quem tem a senha definitiva ganha esta autoridade; o resto da API exige ela. */
    public static final String READY = "ACCOUNT_READY";

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    SecretKey jwtKey(AuthProperties props) {
        byte[] secret = props.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException("Falta a variável JWT_SECRET, ou ela tem menos de 32 caracteres.");
        }
        return new SecretKeySpec(secret, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        return NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
    }

    /**
     * Relê o usuário no banco a cada requisição: conta desativada perde o acesso na hora e
     * quem está com senha provisória não ganha a autoridade ACCOUNT_READY.
     */
    @Bean
    Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter(UserRepository users) {
        return jwt -> {
            long id;
            try {
                id = Long.parseLong(jwt.getSubject());
            } catch (NumberFormatException e) {
                throw new InvalidBearerTokenException("Token inválido.");
            }
            var user = users.findById(id)
                    .filter(u -> u.isEnabled())
                    .orElseThrow(() -> new InvalidBearerTokenException("Conta inexistente ou desativada."));
            List<GrantedAuthority> authorities = new ArrayList<>();
            if (!user.isMustChangePassword()) {
                authorities.add(new SimpleGrantedAuthority(READY));
                if (user.isAdmin()) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
                }
            }
            return new JwtAuthenticationToken(jwt, authorities, user.getUsername());
        };
    }
}
