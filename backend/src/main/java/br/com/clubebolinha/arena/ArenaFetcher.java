package br.com.clubebolinha.arena;

import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.profile.ProfileService;
import br.com.clubebolinha.profile.ProfileService.Player;
import br.com.clubebolinha.riot.RiotApiException;
import br.com.clubebolinha.riot.RiotClient;
import br.com.clubebolinha.riot.dto.MatchDto;
import br.com.clubebolinha.riot.dto.ParticipantDto;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Busca na Riot (match-v5 por puuid) as partidas de Arena (filas 1740 e 1750, modo CHERRY) jogadas dentro da janela da
 * noite e guarda as que têm 2 ou mais jogadores da noite. Não é transacional: cada gravação é uma transação curta.
 */
@Component
public class ArenaFetcher {

    private static final Logger log = LoggerFactory.getLogger(ArenaFetcher.class);
    static final List<Integer> QUEUES = List.of(1740, 1750);
    static final Duration MAX_WAIT = Duration.ofSeconds(30);
    static final int MAX_RETRIES = 3;

    public record Result(int imported, int ignored, String note) {
    }

    private final RiotClient riot;
    private final ArenaService service;
    private final ProfileService profiles;
    private final Map<Long, ReentrantLock> locks = new ConcurrentHashMap<>();
    /** Partidas já vistas que não contam (poucos jogadores da noite, outra fila...). */
    private final Map<Long, Set<String>> ignored = new ConcurrentHashMap<>();

    public ArenaFetcher(RiotClient riot, ArenaService service, ProfileService profiles) {
        this.riot = riot;
        this.service = service;
        this.profiles = profiles;
    }

    /** Busca até {@code end} (agora, ou o fim das 6 h). Só uma busca por noite ao mesmo tempo. */
    public Result fetch(Long nightId, Instant end) {
        ReentrantLock lock = locks.computeIfAbsent(nightId, k -> new ReentrantLock());
        if (!lock.tryLock()) {
            throw new ApiException(HttpStatus.CONFLICT, "Já tem uma busca em andamento para essa noite.");
        }
        try {
            return run(nightId, end);
        } finally {
            lock.unlock();
        }
    }

    private Result run(Long nightId, Instant end) {
        ArenaNight night = service.night(nightId);
        Instant start = night.getCreatedAt();
        Set<Long> everyone = new HashSet<>();
        service.roundPlayersOf(nightId).forEach(rp -> everyone.add(rp.getUserId()));
        service.roster(nightId).forEach(ap -> everyone.add(ap.getUserId()));
        Map<Long, String> puuidOf = new HashMap<>();
        for (Player p : profiles.players()) {
            puuidOf.put(p.userId(), p.puuid());
        }
        Map<String, Long> userOfPuuid = new HashMap<>();
        for (Long uid : everyone) {
            String puuid = puuidOf.get(uid);
            if (puuid != null) {
                userOfPuuid.put(puuid, uid);
            }
        }

        int imported = 0;
        int skipped = 0;
        String note = null;
        Set<String> seen = ignored.computeIfAbsent(nightId, k -> ConcurrentHashMap.newKeySet());
        try {
            Set<String> matchIds = new LinkedHashSet<>();
            for (String puuid : userOfPuuid.keySet()) {
                for (Integer queue : QUEUES) {
                    matchIds.addAll(withRetry(() -> riot.matchIds(puuid, start.getEpochSecond(), end.getEpochSecond(),
                            queue, 0, 100)));
                }
            }
            record Candidate(MatchDto m, Instant startedAt, List<ArenaService.Line> lines) {
            }
            List<Candidate> found = new ArrayList<>();
            for (String id : matchIds) {
                if (seen.contains(id) || service.hasMatch(nightId, id)) {
                    continue;
                }
                MatchDto m;
                try {
                    m = withRetry(() -> riot.match(id));
                } catch (RiotApiException e) {
                    if (e.status() == HttpStatus.NOT_FOUND) {
                        skipped++;
                        continue;
                    }
                    throw e;
                }
                List<ArenaService.Line> lines = accept(m, start, end, userOfPuuid);
                Instant startedAt = lines == null ? null : startedAt(m);
                if (lines == null) {
                    seen.add(id);
                    skipped++;
                } else {
                    found.add(new Candidate(m, startedAt, lines));
                }
            }
            // do mais antigo para o mais novo: cada partida entra na rodada certa (uma por rodada)
            found.sort(java.util.Comparator.comparing(Candidate::startedAt));
            for (Candidate c : found) {
                Set<Long> userIds = new HashSet<>();
                c.lines().forEach(l -> userIds.add(l.userId()));
                Long roundId = service.linkRound(nightId, c.startedAt(), userIds);
                try {
                    if (service.storeMatch(nightId, c.m(), c.startedAt(), c.lines(), roundId)) {
                        imported++;
                    }
                } catch (DataIntegrityViolationException e) {
                    // outra cópia do back gravou primeiro; o banco recusou a repetida
                    log.info("Noite {}: partida já gravada por outra busca", nightId);
                }
            }
        } catch (RiotApiException e) {
            note = e.status() == HttpStatus.TOO_MANY_REQUESTS
                    ? "A Riot pediu para esperar" + (e.retryAfter() == null ? "." : " " + e.retryAfter().toSeconds() + " s.")
                            + " Tente buscar de novo daqui a pouco."
                    : "A Riot não respondeu direito: " + e.getMessage();
            log.warn("Busca da noite {} parou: {}", nightId, e.getMessage());
        }
        if (note == null) {
            note = imported == 0 ? "Nenhuma partida nova." : imported + (imported == 1 ? " partida nova." : " partidas novas.");
        }
        service.noteFetch(nightId, note.length() > 300 ? note.substring(0, 300) : note);
        return new Result(imported, skipped, note);
    }

    /** Devolve as linhas dos jogadores da noite, ou null se a partida não conta. */
    private List<ArenaService.Line> accept(MatchDto m, Instant start, Instant end, Map<String, Long> userOfPuuid) {
        if (m == null || m.info() == null || m.metadata() == null || m.metadata().matchId() == null
                || m.info().participants() == null) {
            return null;
        }
        if (m.info().queueId() == null || !QUEUES.contains(m.info().queueId())
                || !"CHERRY".equalsIgnoreCase(m.info().gameMode())) {
            return null;
        }
        Instant at = startedAt(m);
        if (at == null || at.isBefore(start) || at.isAfter(end)) {
            return null;
        }
        List<ArenaService.Line> lines = new ArrayList<>();
        Set<Long> counted = new HashSet<>();
        for (ParticipantDto p : m.info().participants()) {
            Long uid = p.puuid() == null ? null : userOfPuuid.get(p.puuid());
            if (uid == null || !counted.add(uid)) {
                continue;
            }
            lines.add(new ArenaService.Line(uid, p));
        }
        return lines.size() >= 2 ? lines : null;
    }

    private static Instant startedAt(MatchDto m) {
        Long ts = m.info().gameStartTimestamp() != null ? m.info().gameStartTimestamp() : m.info().gameCreation();
        return ts == null ? null : Instant.ofEpochMilli(ts);
    }

    /** Respeita o Retry-After da Riot num 429: espera (até 30 s) e tenta de novo, no máximo 3 vezes. */
    private <T> T withRetry(java.util.function.Supplier<T> call) {
        for (int attempt = 1; ; attempt++) {
            try {
                return call.get();
            } catch (RiotApiException e) {
                if (e.status() != HttpStatus.TOO_MANY_REQUESTS || attempt >= MAX_RETRIES) {
                    throw e;
                }
                Duration wait = e.retryAfter() == null ? Duration.ofSeconds(2) : e.retryAfter();
                if (wait.compareTo(MAX_WAIT) > 0) {
                    throw e;
                }
                try {
                    Thread.sleep(wait.toMillis());
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    /** Fecha a noite depois de uma última busca (falha da Riot só vira nota; não impede o fechamento). */
    public void closeWithFinalFetch(Long nightId, Instant end, Instant closedAt) {
        try {
            fetch(nightId, end);
        } catch (ApiException e) {
            log.info("Noite {}: fechando sem busca final ({})", nightId, e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Noite {}: busca final falhou: {}", nightId, e.getMessage());
        }
        service.finish(nightId, ArenaNight.Status.ENCERRADA, closedAt);
        ignored.remove(nightId);
        locks.remove(nightId);
    }
}
