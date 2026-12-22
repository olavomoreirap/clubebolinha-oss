package br.com.clubebolinha.arena;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface ArenaNightRepository extends JpaRepository<ArenaNight, Long> {
    List<ArenaNight> findAllByStatusAndCreatedAtBefore(ArenaNight.Status status, Instant before);
}

interface ArenaPlayerRepository extends JpaRepository<ArenaPlayer, Long> {
    List<ArenaPlayer> findAllByNightId(Long nightId);
    List<ArenaPlayer> findAllByNightIdIn(Collection<Long> nightIds);
}

interface ArenaMatchRepository extends JpaRepository<ArenaMatch, Long> {
    List<ArenaMatch> findAllByNightIdOrderByStartedAtAsc(Long nightId);
    List<ArenaMatch> findAllByNightIdIn(Collection<Long> nightIds);
    boolean existsByNightIdAndMatchId(Long nightId, String matchId);
    boolean existsByRoundId(Long roundId);
}

interface ArenaMatchPlayerRepository extends JpaRepository<ArenaMatchPlayer, Long> {
    List<ArenaMatchPlayer> findAllByMatchIdIn(Collection<Long> matchIds);
}

interface ArenaRoundRepository extends JpaRepository<ArenaRound, Long> {
    List<ArenaRound> findAllByNightIdOrderByNumberAsc(Long nightId);
    List<ArenaRound> findAllByNightIdIn(Collection<Long> nightIds);
}

interface ArenaRoundPlayerRepository extends JpaRepository<ArenaRoundPlayer, Long> {
    List<ArenaRoundPlayer> findAllByRoundIdIn(Collection<Long> roundIds);
}
