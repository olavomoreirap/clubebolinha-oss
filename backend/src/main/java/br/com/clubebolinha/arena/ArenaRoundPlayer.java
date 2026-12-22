package br.com.clubebolinha.arena;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "arena_round_players")
public class ArenaRoundPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "round_id", nullable = false)
    private Long roundId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private int team;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    protected ArenaRoundPlayer() {
    }

    public ArenaRoundPlayer(Long roundId, Long userId, int team, Instant joinedAt) {
        this.roundId = roundId;
        this.userId = userId;
        this.team = team;
        this.joinedAt = joinedAt;
    }

    public Long getRoundId() { return roundId; }
    public Long getUserId() { return userId; }
    public int getTeam() { return team; }
    public Instant getJoinedAt() { return joinedAt; }
    public Instant getLeftAt() { return leftAt; }
    public boolean isCurrent() { return leftAt == null; }
    public void leave(Instant at) { this.leftAt = at; }

    /** Estava no time no instante t (entre entrar e sair)? */
    public boolean wasIn(Instant t) {
        return !t.isBefore(joinedAt) && (leftAt == null || !t.isAfter(leftAt));
    }
}
