package br.com.clubebolinha.admin;

import br.com.clubebolinha.profile.ProfileService;
import br.com.clubebolinha.user.AppUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Só admin (regra em SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/users")
class AdminUserController {

    record CreateRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,30}$",
                    message = "Use 3 a 30 letras, números, ponto, hífen ou sublinhado.") String username,
            @NotBlank @Size(min = 8, max = 72) String temporaryPassword) {
    }

    record ResetRequest(@NotBlank @Size(min = 8, max = 72) String temporaryPassword) {
    }

    record EnabledRequest(boolean enabled) {
    }

    record AdminRequest(boolean admin) {
    }

    record DiscordRequest(@Size(max = 40) String discordId) {
    }

    record UserRow(Long id, String username, String role, boolean enabled, boolean mustChangePassword,
                   Instant createdAt, String discordId) {
        static UserRow of(AppUser u, String discordId) {
            return new UserRow(u.getId(), u.getUsername(), u.getRole().name(), u.isEnabled(),
                    u.isMustChangePassword(), u.getCreatedAt(), discordId);
        }
    }

    private final AdminUserService service;

    private final ProfileService profiles;

    AdminUserController(AdminUserService service, ProfileService profiles) {
        this.service = service;
        this.profiles = profiles;
    }

    private UserRow row(AppUser u) {
        return UserRow.of(u, profiles.discordIds().get(u.getId()));
    }

    @GetMapping
    List<UserRow> list() {
        Map<Long, String> discordIds = profiles.discordIds();
        return service.list().stream().map(u -> UserRow.of(u, discordIds.get(u.getId()))).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    UserRow create(@Valid @RequestBody CreateRequest req) {
        return row(service.create(req.username(), req.temporaryPassword()));
    }

    @PostMapping("/{id}/reset-password")
    UserRow reset(@PathVariable long id, @Valid @RequestBody ResetRequest req) {
        return row(service.resetPassword(id, req.temporaryPassword()));
    }

    @PatchMapping("/{id}/enabled")
    UserRow enabled(@PathVariable long id, @RequestBody EnabledRequest req, Principal actor) {
        return row(service.setEnabled(id, req.enabled(), actor.getName()));
    }

    @PatchMapping("/{id}/admin")
    UserRow admin(@PathVariable long id, @RequestBody AdminRequest req, Principal actor) {
        return row(service.setAdmin(id, req.admin(), actor.getName()));
    }

    @PatchMapping("/{id}/discord")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void discord(@PathVariable long id, @Valid @RequestBody DiscordRequest req) {
        profiles.setDiscordId(id, req.discordId());
    }
}
