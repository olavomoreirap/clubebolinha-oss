package br.com.clubebolinha.programinha;

import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chave do programinha: 32 bytes do SecureRandom, mostrada uma vez só. Fica guardado só o SHA-256 (basta, porque a
 * chave é aleatória e longa). Uma chave por conta: gerar de novo troca a anterior; revogar apaga.
 */
@Service
public class ProgramKeyService {

    static final String PREFIX = "cbp_";

    public record Status(boolean active, Instant createdAt, Instant lastUsedAt) {
    }

    public record Created(String key, Instant createdAt) {
    }

    private final ProgramKeyRepository keys;
    private final UserRepository users;
    private final SecureRandom random = new SecureRandom();

    public ProgramKeyService(ProgramKeyRepository keys, UserRepository users) {
        this.keys = keys;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public Status status(String username) {
        return keys.findById(user(username).getId())
                .map(k -> new Status(true, k.getCreatedAt(), k.getLastUsedAt()))
                .orElse(new Status(false, null, null));
    }

    @Transactional
    public Created generate(String username) {
        AppUser me = user(username);
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String key = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        ProgramKey k = keys.findById(me.getId()).orElse(null);
        if (k == null) {
            k = new ProgramKey(me.getId(), hash(key));
        } else {
            k.replace(hash(key));
        }
        keys.save(k);
        return new Created(key, k.getCreatedAt());
    }

    @Transactional
    public void revoke(String username) {
        keys.findById(user(username).getId()).ifPresent(keys::delete);
    }

    /** Dono da chave, se ela existe e a conta está ativa. Compara o hash em tempo constante. */
    @Transactional
    public Optional<AppUser> authenticate(String presented) {
        if (presented == null || !presented.startsWith(PREFIX) || presented.length() > 100) {
            return Optional.empty();
        }
        String h = hash(presented);
        return keys.findByKeyHash(h)
                .filter(k -> MessageDigest.isEqual(k.getKeyHash().getBytes(StandardCharsets.US_ASCII),
                        h.getBytes(StandardCharsets.US_ASCII)))
                .flatMap(k -> users.findById(k.getUserId()).filter(AppUser::isEnabled).map(u -> {
                    k.touch();
                    return u;
                }));
    }

    static String hash(String key) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private AppUser user(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida."));
    }
}
