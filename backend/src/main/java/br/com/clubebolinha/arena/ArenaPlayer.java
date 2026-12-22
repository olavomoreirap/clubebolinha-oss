package br.com.clubebolinha.arena;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "arena_players")
public class ArenaPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "night_id", nullable = false)
    private Long nightId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    protected ArenaPlayer() {
    }

    public ArenaPlayer(Long nightId, Long userId, Instant joinedAt) {
        this.nightId = nightId;
        this.userId = userId;
        this.joinedAt = joinedAt;
    }

    public Long getNightId() { return nightId; }
    public Long getUserId() { return userId; }
    public Instant getJoinedAt() { return joinedAt; }
    public Instant getLeftAt() { return leftAt; }
    public boolean isCurrent() { return leftAt == null; }
    public void leave(Instant at) { this.leftAt = at; }

    /** Volta para a lista da noite (entre rodadas). */
    public void rejoin(Instant at) {
        this.leftAt = null;
        this.joinedAt = at;
    }

    /** Estava na noite no instante t (entre entrar e sair)? */
    public boolean wasIn(Instant t) {
        return !t.isBefore(joinedAt) && (leftAt == null || !t.isAfter(leftAt));
    }
}
