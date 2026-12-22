package br.com.clubebolinha.auth;

import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    record LoginRequest(@NotBlank @Size(max = 100) String username, @NotBlank @Size(max = 200) String password) {
    }

    record ChangePasswordRequest(@NotBlank @Size(max = 200) String currentPassword,
                                 @NotBlank @Size(min = 8, max = 72) String newPassword) {
        /** Regra da senha definitiva: 8+ caracteres, minúscula, maiúscula, número e caractere especial. */
        String weakness() {
            String p = newPassword;
            if (p.length() < 8) return "A nova senha precisa ter pelo menos 8 caracteres.";
            if (p.chars().noneMatch(Character::isLowerCase)) return "A nova senha precisa ter uma letra minúscula.";
            if (p.chars().noneMatch(Character::isUpperCase)) return "A nova senha precisa ter uma letra maiúscula.";
            if (p.chars().noneMatch(Character::isDigit)) return "A nova senha precisa ter um número.";
            if (p.chars().allMatch(Character::isLetterOrDigit)) return "A nova senha precisa ter um caractere especial.";
            return null;
        }
    }

    record UserView(Long id, String username, String role, boolean mustChangePassword) {
        static UserView of(AppUser u) {
            return new UserView(u.getId(), u.getUsername(), u.getRole().name(), u.isMustChangePassword());
        }
    }

    record LoginResponse(String token, Instant expiresAt, UserView user) {
    }

    private final AuthService auth;
    private final UserRepository users;

    AuthController(AuthService auth, UserRepository users) {
        this.auth = auth;
        this.users = users;
    }

    @PostMapping("/login")
    LoginResponse login(@Valid @RequestBody LoginRequest req) {
        var s = auth.login(req.username(), req.password());
        return new LoginResponse(s.token(), s.expiresAt(), UserView.of(s.user()));
    }

    @GetMapping("/me")
    UserView me(Principal principal) {
        return users.findByUsername(principal.getName())
                .map(UserView::of)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida."));
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(Principal principal, @Valid @RequestBody ChangePasswordRequest req) {
        String weak = req.weakness();
        if (weak != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, weak);
        }
        auth.changePassword(principal.getName(), req.currentPassword(), req.newPassword());
    }
}
