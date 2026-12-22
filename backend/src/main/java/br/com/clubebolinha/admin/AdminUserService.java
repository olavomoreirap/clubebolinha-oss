package br.com.clubebolinha.admin;

import br.com.clubebolinha.auth.LoginAttempts;
import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final LoginAttempts attempts;

    public AdminUserService(UserRepository users, PasswordEncoder encoder, LoginAttempts attempts) {
        this.users = users;
        this.encoder = encoder;
        this.attempts = attempts;
    }

    @Transactional(readOnly = true)
    public List<AppUser> list() {
        return users.findAllByOrderByUsernameAsc();
    }

    @Transactional
    public AppUser create(String rawUsername, String temporaryPassword) {
        String username = rawUsername.trim().toLowerCase();
        if (users.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "Esse usuário já existe.");
        }
        return users.save(new AppUser(username, encoder.encode(temporaryPassword), Role.PLAYER, true));
    }

    @Transactional
    public AppUser resetPassword(long id, String temporaryPassword) {
        AppUser u = find(id);
        u.setPassword(encoder.encode(temporaryPassword), true);
        attempts.success(u.getUsername());
        return u;
    }

    @Transactional
    public AppUser setEnabled(long id, boolean enabled, String actor) {
        AppUser u = find(id);
        if (!enabled && u.getUsername().equals(actor)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Você não pode desativar a própria conta.");
        }
        u.setEnabled(enabled);
        return u;
    }

    @Transactional
    public AppUser setAdmin(long id, boolean admin, String actor) {
        AppUser u = find(id);
        if (!admin && u.getUsername().equals(actor)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Você não pode remover o próprio acesso de admin.");
        }
        u.setRole(admin ? Role.ADMIN : Role.PLAYER);
        return u;
    }

    private AppUser find(long id) {
        return users.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Conta não encontrada."));
    }
}
