package br.com.clubebolinha.bode;

import br.com.clubebolinha.config.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Votação do bode expiatório. Nada fica em memória e não há job: "encerrada" é calculado na leitura
 * (passou do prazo ou todo mundo que jogou já votou). Só o voto decide.
 */
@Service
public class BodeService {

    static final Duration PRAZO = Duration.ofHours(24);
    private static final int VOTOS_MINIMOS = 2;

    public record Person(Long userId, String name, Integer profileIconId) {
    }

    public record Tally(Long userId, String name, Integer profileIconId, int votes) {
    }

    /**
     * Com a votação aberta só saem a contagem de quem votou e o próprio voto: results e bodes ficam nulos.
     * Fechada: votos por candidato (nunca quem votou em quem) e os bodes (lista vazia = ninguém levou a culpa).
     */
    public record View(Long id, boolean open, Instant closesAt, int voted, int voters, boolean canVote,
                       List<Person> candidates, Long myVote, List<Tally> results, List<Long> bodes) {
    }

    public record Pendente(Long id, String mode, Long seriesId, Long nightId) {
    }

    /** Um bode de votação encerrada, na data do jogo. */
    public record Culpa(Long userId, Instant at) {
    }

    private record Votacao(long id, Long seriesId, Long arenaMatchId, String losingTeam, Instant closesAt) {
    }

    private record State(Set<Long> voters, Set<Long> candidates, Map<Long, Long> votes, boolean open) {
    }

    private static final String SELECT = "SELECT id, series_id, arena_match_id, losing_team, closes_at FROM bode_votacoes";

    private final JdbcTemplate jdbc;

    BodeService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- abrir e apagar (sempre dentro da transação de quem fechou a série ou gravou a partida)

    /**
     * Chamado a cada recálculo da série. loser é nulo quando ela não está ENCERRADA. Votação nova só nasce quando a
     * série acabou de fechar ou quando uma correção mudou o time perdedor de uma votação que já existia
     * (série antiga, sem votação, continua sem).
     */
    public void seriesRecalculated(Long seriesId, boolean justFinished, String loser) {
        List<Votacao> found = find(SELECT + " WHERE series_id = ?", seriesId);
        if (!found.isEmpty()) {
            if (found.get(0).losingTeam().equals(loser)) {
                return;
            }
            delete(found.get(0).id());
        } else if (!justFinished) {
            return;
        }
        if (loser != null) {
            open(seriesId, null, loser);
        }
    }

    public void openArena(Long arenaMatchId) {
        open(null, arenaMatchId, null);
    }

    private void open(Long seriesId, Long arenaMatchId, String loser) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        jdbc.update("INSERT INTO bode_votacoes (series_id, arena_match_id, losing_team, opened_at, closes_at) VALUES (?, ?, ?, ?, ?)",
                seriesId, arenaMatchId, loser, now, now.plus(PRAZO));
    }

    private void delete(long id) {
        jdbc.update("DELETE FROM bode_votos WHERE votacao_id = ?", id);
        jdbc.update("DELETE FROM bode_votacoes WHERE id = ?", id);
    }

    // ---------- votar

    @Transactional
    public View vote(String username, Long votacaoId, Long votedId) {
        long me = userId(username);
        // trava a votação: votos ao mesmo tempo passam um por vez, então o último voto fecha de verdade
        List<Votacao> found = find(SELECT + " WHERE id = ? FOR UPDATE", votacaoId);
        if (found.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Votação não encontrada.");
        }
        Votacao v = found.get(0);
        State s = state(v);
        if (!s.voters().contains(me)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só quem jogou pode votar.");
        }
        if (!s.open()) {
            throw new ApiException(HttpStatus.CONFLICT, "Essa votação já fechou.");
        }
        if (votedId == null || votedId == me || !s.candidates().contains(votedId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Escolha outra pessoa da lista.");
        }
        if (jdbc.update("UPDATE bode_votos SET voted_id = ? WHERE votacao_id = ? AND voter_id = ?", votedId, v.id(), me) == 0) {
            jdbc.update("INSERT INTO bode_votos (votacao_id, voter_id, voted_id) VALUES (?, ?, ?)", v.id(), me, votedId);
        }
        return view(v, me);
    }

    // ---------- leitura

    public View get(String username, Long votacaoId) {
        long me = userId(username);
        return find(SELECT + " WHERE id = ?", votacaoId).stream().findFirst().map(v -> view(v, me))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Votação não encontrada."));
    }

    public View forSeries(Long seriesId, Long viewerId) {
        return find(SELECT + " WHERE series_id = ?", seriesId).stream().findFirst().map(v -> view(v, viewerId)).orElse(null);
    }

    public View forArenaMatch(Long arenaMatchId, Long viewerId) {
        return find(SELECT + " WHERE arena_match_id = ?", arenaMatchId).stream().findFirst().map(v -> view(v, viewerId))
                .orElse(null);
    }

    /** Votações abertas em que a pessoa pode votar e ainda não votou. */
    public List<Pendente> pending(long userId) {
        List<Pendente> out = new ArrayList<>();
        for (Votacao v : find(SELECT + " WHERE closes_at > ? ORDER BY closes_at", OffsetDateTime.now(ZoneOffset.UTC))) {
            State s = state(v);
            if (!s.open() || !s.voters().contains(userId) || s.votes().containsKey(userId)) {
                continue;
            }
            Long night = v.arenaMatchId() == null ? null
                    : jdbc.queryForObject("SELECT night_id FROM arena_matches WHERE id = ?", Long.class, v.arenaMatchId());
            out.add(new Pendente(v.id(), v.seriesId() != null ? "MAYHEM" : "ARENA", v.seriesId(), night));
        }
        return out;
    }

    /** Bodes das votações encerradas do modo (MAYHEM ou ARENA), com a data do jogo dentro de [from, to). */
    public List<Culpa> culpas(String mode, Instant from, Instant to) {
        String sql = mode.equals("MAYHEM")
                ? SELECT + " WHERE series_id IS NOT NULL" : SELECT + " WHERE arena_match_id IS NOT NULL";
        List<Culpa> out = new ArrayList<>();
        for (Votacao v : find(sql)) {
            Instant at = v.seriesId() != null
                    ? jdbc.queryForObject("SELECT MAX(played_at) FROM series_games WHERE series_id = ?", OffsetDateTime.class, v.seriesId()).toInstant()
                    : jdbc.queryForObject("SELECT started_at FROM arena_matches WHERE id = ?", OffsetDateTime.class, v.arenaMatchId()).toInstant();
            if (from != null && (at.isBefore(from) || !at.isBefore(to))) {
                continue;
            }
            State s = state(v);
            if (!s.open()) {
                winners(tally(s)).forEach(u -> out.add(new Culpa(u, at)));
            }
        }
        return out;
    }

    private View view(Votacao v, long viewer) {
        State s = state(v);
        Map<Long, Person> people = people(s.candidates());
        List<Person> candidates = people.values().stream().filter(p -> p.userId() != viewer)
                .sorted(Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER)).toList();
        List<Tally> results = null;
        List<Long> bodes = null;
        if (!s.open()) {
            Map<Long, Integer> counts = tally(s);
            results = counts.entrySet().stream().map(e -> {
                Person p = people.get(e.getKey());
                return new Tally(p.userId(), p.name(), p.profileIconId(), e.getValue());
            }).sorted(Comparator.comparingInt(Tally::votes).reversed()
                    .thenComparing(Tally::name, String.CASE_INSENSITIVE_ORDER)).toList();
            bodes = winners(counts);
        }
        return new View(v.id(), s.open(), v.closesAt(), s.votes().size(), s.voters().size(),
                s.open() && s.voters().contains(viewer), candidates, s.votes().get(viewer), results, bodes);
    }

    private State state(Votacao v) {
        Set<Long> voters = new LinkedHashSet<>();
        Set<Long> candidates = new LinkedHashSet<>();
        if (v.seriesId() != null) {
            jdbc.query("""
                    SELECT DISTINCT gp.user_id, sp.team FROM series_game_players gp
                    JOIN series_games g ON g.id = gp.game_id
                    JOIN series_players sp ON sp.series_id = g.series_id AND sp.user_id = gp.user_id
                    WHERE g.series_id = ?""", rs -> {
                voters.add(rs.getLong("user_id"));
                if (rs.getString("team").equals(v.losingTeam())) {
                    candidates.add(rs.getLong("user_id"));
                }
            }, v.seriesId());
        } else {
            jdbc.query("SELECT user_id, placement FROM arena_match_players WHERE match_id = ?", rs -> {
                voters.add(rs.getLong("user_id"));
                if (rs.getInt("placement") != 1) {
                    candidates.add(rs.getLong("user_id"));
                }
            }, v.arenaMatchId());
        }
        // só vale voto de quem jogou em quem é candidato (uma correção do admin pode ter tirado alguém)
        Map<Long, Long> votes = new HashMap<>();
        jdbc.query("SELECT voter_id, voted_id FROM bode_votos WHERE votacao_id = ?", rs -> {
            long voter = rs.getLong("voter_id");
            long voted = rs.getLong("voted_id");
            if (voters.contains(voter) && candidates.contains(voted)) {
                votes.put(voter, voted);
            }
        }, v.id());
        boolean open = Instant.now().isBefore(v.closesAt()) && votes.size() < voters.size();
        return new State(voters, candidates, votes, open);
    }

    private static Map<Long, Integer> tally(State s) {
        Map<Long, Integer> out = new LinkedHashMap<>();
        s.votes().values().forEach(u -> out.merge(u, 1, Integer::sum));
        return out;
    }

    /** Mais votados (empate leva todos); com menos de 2 votos válidos não há bode. */
    private static List<Long> winners(Map<Long, Integer> counts) {
        if (counts.values().stream().mapToInt(Integer::intValue).sum() < VOTOS_MINIMOS) {
            return List.of();
        }
        int max = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        return counts.entrySet().stream().filter(e -> e.getValue() == max).map(Map.Entry::getKey).toList();
    }

    private Map<Long, Person> people(Set<Long> ids) {
        Map<Long, Person> out = new LinkedHashMap<>();
        for (Long id : ids) {
            jdbc.query("""
                    SELECT u.id, COALESCE(NULLIF(pr.nickname, ''), u.username) AS name, pr.profile_icon_id
                    FROM users u LEFT JOIN profiles pr ON pr.user_id = u.id WHERE u.id = ?""", rs -> {
                out.put(id, new Person(id, rs.getString("name"), (Integer) rs.getObject("profile_icon_id")));
            }, id);
        }
        return out;
    }

    private List<Votacao> find(String sql, Object... args) {
        return jdbc.query(sql, (rs, i) -> new Votacao(rs.getLong("id"), rs.getObject("series_id", Long.class),
                rs.getObject("arena_match_id", Long.class), rs.getString("losing_team"),
                rs.getObject("closes_at", OffsetDateTime.class).toInstant()), args);
    }

    private long userId(String username) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM users WHERE username = ?", Long.class, username);
        if (ids.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida.");
        }
        return ids.get(0);
    }
}
