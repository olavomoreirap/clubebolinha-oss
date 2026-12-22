package br.com.clubebolinha.auth;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Trava no banco: N erros seguidos no mesmo usuário bloqueiam por um tempo. Fica no banco porque o back dorme
 * sem visita e pode ter mais de uma cópia.
 */
@Component
public class LoginAttempts {

    private static final Duration FORGET_AFTER = Duration.ofDays(1);

    private final JdbcTemplate jdbc;
    private final int maxFailures;
    private final Duration lockDuration;
    private final Clock clock;

    public LoginAttempts(AuthProperties props, JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.maxFailures = props.login().maxFailures();
        this.lockDuration = props.login().lockDuration();
        this.clock = clock;
    }

    /** Minutos restantes de bloqueio, ou 0 se pode tentar. */
    public long lockedMinutes(String username) {
        List<Timestamp> until = jdbc.queryForList(
                "SELECT locked_until FROM login_attempts WHERE username = ?", Timestamp.class, key(username));
        if (until.isEmpty() || until.get(0) == null) {
            return 0;
        }
        Duration left = Duration.between(clock.instant(), until.get(0).toInstant());
        if (left.isNegative() || left.isZero()) {
            success(username);
            return 0;
        }
        return Math.max(1, left.plusSeconds(59).toMinutes());
    }

    public void failure(String username) {
        Instant now = clock.instant();
        jdbc.update("DELETE FROM login_attempts WHERE updated_at < ?", Timestamp.from(now.minus(FORGET_AFTER)));
        if (bump(username, now) == 0) {
            try {
                jdbc.update("INSERT INTO login_attempts (username, failures, updated_at) VALUES (?, 1, ?)",
                        key(username), Timestamp.from(now));
            } catch (DuplicateKeyException e) {
                bump(username, now);
            }
        }
        jdbc.update("UPDATE login_attempts SET failures = 0, locked_until = ? WHERE username = ? AND failures >= ?",
                Timestamp.from(now.plus(lockDuration)), key(username), maxFailures);
    }

    public void success(String username) {
        jdbc.update("DELETE FROM login_attempts WHERE username = ?", key(username));
    }

    private int bump(String username, Instant now) {
        return jdbc.update("UPDATE login_attempts SET failures = failures + 1, updated_at = ? WHERE username = ?",
                Timestamp.from(now), key(username));
    }

    private static String key(String username) {
        return username.length() > 100 ? username.substring(0, 100) : username;
    }
}
