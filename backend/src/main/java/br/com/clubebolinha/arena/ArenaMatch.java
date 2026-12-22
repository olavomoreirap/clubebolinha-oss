package br.com.clubebolinha.arena;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "arena_matches")
public class ArenaMatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "night_id", nullable = false)
    private Long nightId;

    @Column(name = "match_id", nullable = false, length = 40)
    private String matchId;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "queue_id", nullable = false)
    private int queueId;

    @Column(name = "round_id")
    private Long roundId;

    @Column(name = "ddragon_version", length = 20)
    private String ddragonVersion;

    protected ArenaMatch() {
    }

    public ArenaMatch(Long nightId, String matchId, Instant startedAt, Integer durationSeconds, int queueId,
                      String ddragonVersion, Long roundId) {
        this.nightId = nightId;
        this.matchId = matchId;
        this.startedAt = startedAt;
        this.durationSeconds = durationSeconds;
        this.queueId = queueId;
        this.ddragonVersion = ddragonVersion;
        this.roundId = roundId;
    }

    public Long getId() { return id; }
    public Long getRoundId() { return roundId; }
    public Long getNightId() { return nightId; }
    public String getMatchId() { return matchId; }
    public Instant getStartedAt() { return startedAt; }
    public Integer getDurationSeconds() { return durationSeconds; }
    public int getQueueId() { return queueId; }
    public String getDdragonVersion() { return ddragonVersion; }
}
