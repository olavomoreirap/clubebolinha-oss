package br.com.clubebolinha.profile;

import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.riot.RiotApiException;
import br.com.clubebolinha.riot.RiotClient;
import br.com.clubebolinha.riot.dto.AccountDto;
import br.com.clubebolinha.riot.dto.SummonerDto;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import br.com.clubebolinha.user.AppUser;
import br.com.clubebolinha.user.UserRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ProfileService {

    private static final Pattern RIOT_ID = Pattern.compile("^(.{3,16})#([A-Za-z0-9]{3,5})$");

    public record Player(Long userId, String name, String gameName, String tagLine, String puuid, Integer profileIconId) {
    }

    /** O que as telas de sorteio listam. lastPlayedAt = último jogo registrado (Mayhem ou Arena); nulo se nunca. */
    public record ListedPlayer(Long userId, String name, String gameName, String tagLine, String puuid, Integer profileIconId,
                               Instant lastPlayedAt) {
    }

    private static final Pattern DISCORD_ID = Pattern.compile("^[0-9]{17,20}$");

    private static final Duration REFRESH_EVERY = Duration.ofDays(1);
    private static final Duration RETRY_AFTER_FAILURE = Duration.ofMinutes(10);

    private final Map<Long, Instant> lastAttempt = new ConcurrentHashMap<>();
    private final ProfileRepository profiles;
    private final UserRepository users;
    private final RiotClient riot;
    private final JdbcTemplate jdbc;

    public ProfileService(ProfileRepository profiles, UserRepository users, RiotClient riot, JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.profiles = profiles;
        this.users = users;
        this.riot = riot;
    }

    public Profile get(String username) {
        AppUser user = user(username);
        return profiles.findById(user.getId()).orElseGet(() -> profiles.save(new Profile(user.getId())));
    }

    public Profile update(String username, String nickname, boolean showInRanking) {
        Profile p = get(username);
        String clean = nickname == null ? "" : nickname.trim();
        if (!clean.isEmpty() && clean.length() < 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "O apelido precisa ter pelo menos 2 caracteres.");
        }
        p.setNickname(clean.isEmpty() ? null : clean);
        p.setShowInRanking(showInRanking);
        return profiles.save(p);
    }

    public Profile setMyDiscordId(String username, String discordId) {
        return saveDiscordId(get(username), discordId);
    }

    /** Para o admin preencher ou apagar o ID de qualquer conta. */
    public String setDiscordId(Long userId, String discordId) {
        if (!users.existsById(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Conta não encontrada.");
        }
        Profile p = profiles.findById(userId).orElseGet(() -> new Profile(userId));
        return saveDiscordId(p, discordId).getDiscordId();
    }

    /** IDs do Discord cadastrados, por usuário. Só para o dono, o admin e o aviso de sorteio. */
    public Map<Long, String> discordIds() {
        return profiles.findAllByDiscordIdIsNotNull().stream()
                .collect(Collectors.toMap(Profile::getUserId, Profile::getDiscordId));
    }

    private Profile saveDiscordId(Profile p, String raw) {
        String clean = raw == null ? "" : raw.trim();
        if (!clean.isEmpty() && !DISCORD_ID.matcher(clean).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "O ID do Discord tem só números, de 17 a 20 dígitos.");
        }
        String taken = "Esse ID do Discord já está em outra conta.";
        if (!clean.isEmpty() && profiles.existsByDiscordIdAndUserIdNot(clean, p.getUserId())) {
            throw new ApiException(HttpStatus.CONFLICT, taken);
        }
        p.setDiscordId(clean.isEmpty() ? null : clean);
        try {
            return profiles.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, taken);
        }
    }

    /** Confere o Riot ID na Riot e guarda puuid, nome e tag como ela devolve. A chamada à Riot fica fora de transação. */
    public Profile linkRiotId(String username, String riotId) {
        Matcher m = RIOT_ID.matcher(riotId == null ? "" : riotId.trim());
        if (!m.matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Riot ID inválido. Use o formato Nome#TAG (nome de 3 a 16 caracteres, tag de 3 a 5 letras ou números).");
        }
        AccountDto account = lookup(m.group(1).trim(), m.group(2));
        Profile p = get(username);
        if (profiles.existsByPuuidAndUserIdNot(account.puuid(), p.getUserId())) {
            throw new ApiException(HttpStatus.CONFLICT, "Esse Riot ID já está vinculado a outra conta.");
        }
        p.linkRiot(account.puuid(), account.gameName(), account.tagLine());
        fetchSummoner(p);
        try {
            return profiles.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "Esse Riot ID já está vinculado a outra conta.");
        }
    }

    /** Meu perfil, com o ícone atualizado se já passou um dia (a Riot fora do ar só deixa o valor antigo). */
    public Profile getFresh(String username) {
        Profile p = get(username);
        return refreshIfStale(p);
    }

    /** Atualiza ícone e nível de um jogador vinculado se passou mais de um dia. Nunca lança por falha da Riot. */
    public Profile refreshIfStale(Profile p) {
        if (p.getPuuid() == null) {
            return p;
        }
        Instant tried = lastAttempt.get(p.getUserId());
        if (!stale(p) || (tried != null && tried.isAfter(Instant.now().minus(RETRY_AFTER_FAILURE)))) {
            return p;
        }
        if (fetchSummoner(p)) {
            return profiles.save(p);
        }
        return p;
    }

    /** Todos os vinculados que passaram de um dia; para na primeira falha (429/503) e tenta no dia seguinte. */
    public int refreshAllStale() {
        int done = 0;
        for (Profile p : profiles.findAllByPuuidIsNotNull()) {
            if (!stale(p)) {
                continue;
            }
            if (!fetchSummoner(p)) {
                break;
            }
            profiles.save(p);
            done++;
        }
        return done;
    }

    private static boolean stale(Profile p) {
        return p.getSummonerSyncedAt() == null || p.getSummonerSyncedAt().isBefore(Instant.now().minus(REFRESH_EVERY));
    }

    /** Busca ícone e nível. true se atualizou; em qualquer falha da Riot mantém o que já havia. */
    private boolean fetchSummoner(Profile p) {
        lastAttempt.put(p.getUserId(), Instant.now());
        try {
            SummonerDto s = riot.summonerByPuuid(p.getPuuid());
            if (s == null || s.profileIconId() == null) {
                return false;
            }
            p.setSummoner(s.profileIconId(), s.summonerLevel() == null ? null : s.summonerLevel().intValue(), Instant.now());
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** O profileIcon que veio numa partida da Arena vale como ícone atual (mantém o nível). */
    public void applyMatchIcon(Long userId, Integer profileIconId) {
        if (profileIconId == null || profileIconId <= 0) {
            return;
        }
        profiles.findById(userId).ifPresent(p -> {
            if (p.getPuuid() != null && !profileIconId.equals(p.getProfileIconId())) {
                p.setSummoner(profileIconId, p.getSummonerLevel(), Instant.now());
                profiles.save(p);
            }
        });
    }

    public Profile unlinkRiotId(String username) {
        Profile p = get(username);
        p.unlinkRiot();
        return profiles.save(p);
    }

    /** Jogadores com conta ativa e Riot ID, para os sorteios. */
    public List<Player> players() {
        List<Profile> linked = profiles.findAllByPuuidIsNotNull();
        Map<Long, AppUser> byId = users.findAllById(linked.stream().map(Profile::getUserId).toList()).stream()
                .collect(Collectors.toMap(AppUser::getId, Function.identity()));
        return linked.stream()
                .filter(p -> byId.get(p.getUserId()) != null && byId.get(p.getUserId()).isEnabled())
                .map(p -> new Player(p.getUserId(),
                        p.getNickname() != null ? p.getNickname() : byId.get(p.getUserId()).getUsername(),
                        p.getGameName(), p.getTagLine(), p.getPuuid(), p.getProfileIconId()))
                .sorted(Comparator.comparing(pl -> pl.name().toLowerCase()))
                .toList();
    }

    public List<ListedPlayer> listedPlayers() {
        Map<Long, Instant> last = new HashMap<>();
        jdbc.query("""
                SELECT user_id, MAX(at) AS at FROM (
                    SELECT gp.user_id, g.played_at AS at FROM series_game_players gp JOIN series_games g ON g.id = gp.game_id
                    UNION ALL
                    SELECT mp.user_id, m.started_at AS at FROM arena_match_players mp JOIN arena_matches m ON m.id = mp.match_id
                ) jogos GROUP BY user_id""", rs -> {
            last.put(rs.getLong("user_id"), rs.getObject("at", OffsetDateTime.class).toInstant());
        });
        return players().stream()
                .map(p -> new ListedPlayer(p.userId(), p.name(), p.gameName(), p.tagLine(), p.puuid(), p.profileIconId(),
                        last.get(p.userId())))
                .toList();
    }

    private AccountDto lookup(String gameName, String tagLine) {
        try {
            AccountDto a = riot.accountByRiotId(gameName, tagLine);
            if (a == null || a.puuid() == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Não achei esse Riot ID na Riot.");
            }
            return a;
        } catch (RiotApiException e) {
            if (e.status() == HttpStatus.NOT_FOUND) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Não achei esse Riot ID na Riot. Confira o nome e a tag.");
            }
            if (e.status() == HttpStatus.TOO_MANY_REQUESTS) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "A Riot limitou as consultas. Tente em instantes.");
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "A Riot está fora do ar ou indisponível. Tente em instantes.");
        }
    }

    private AppUser user(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida."));
    }
}
