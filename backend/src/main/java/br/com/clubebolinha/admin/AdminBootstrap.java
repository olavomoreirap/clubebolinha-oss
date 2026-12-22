package br.com.clubebolinha.admin;

import br.com.clubebolinha.auth.AuthProperties;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.Role;
import br.com.clubebolinha.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Cria o primeiro admin (senha provisória) se ainda não existir nenhum. */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuthProperties props;

    AdminBootstrap(UserRepository users, PasswordEncoder encoder, AuthProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        String username = props.admin().username().trim().toLowerCase();
        String password = props.admin().initialPassword();
        if (username.isEmpty() || password.isEmpty()) {
            log.warn("Nenhum admin existe e ADMIN_USERNAME/ADMIN_INITIAL_PASSWORD não estão definidos.");
            return;
        }
        if (users.existsByUsername(username)) {
            log.warn("O usuário '{}' já existe e não é admin; admin inicial não criado.", username);
            return;
        }
        users.save(new AppUser(username, encoder.encode(password), Role.ADMIN, true));
        log.info("Admin inicial '{}' criado (troca de senha obrigatória no primeiro login).", username);
    }
}
