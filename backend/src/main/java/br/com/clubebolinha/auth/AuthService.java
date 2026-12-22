package br.com.clubebolinha.auth;

import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    /** Hash de uma senha qualquer: gasta o mesmo tempo quando o usuário não existe. */
    private final String dummyHash;

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final LoginAttempts attempts;
    private final AuthProperties props;
    private final Clock clock;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtEncoder jwtEncoder,
                       LoginAttempts attempts, AuthProperties props, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.jwtEncoder = jwtEncoder;
        this.attempts = attempts;
        this.props = props;
        this.clock = clock;
        this.dummyHash = encoder.encode("senha-que-ninguem-usa");
    }

    public record Session(String token, Instant expiresAt, AppUser user) {
    }

    /** Sem transação: o registro do erro precisa ficar gravado mesmo quando o login lança. */
    public Session login(String rawUsername, String password) {
        String username = rawUsername.trim().toLowerCase();
        long locked = attempts.lockedMinutes(username);
        if (locked > 0) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Muitas tentativas. Tente de novo em " + locked + " min.");
        }
        AppUser user = users.findByUsername(username).orElse(null);
        boolean passwordOk = encoder.matches(password, user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !passwordOk || !user.isEnabled()) {
            attempts.failure(username);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Usuário ou senha inválidos.");
        }
        attempts.success(username);
        return issue(user);
    }

    @Transactional
    public void changePassword(String username, String current, String next) {
        AppUser user = users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida."));
        if (!encoder.matches(current, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Senha atual incorreta.");
        }
        if (current.equals(next)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A nova senha precisa ser diferente da atual.");
        }
        user.setPassword(encoder.encode(next), false);
    }

    private Session issue(AppUser user) {
        Instant now = clock.instant();
        Instant exp = now.plus(props.jwt().ttl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("clubebolinha")
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(exp)
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Session(token, exp, user);
    }
}
