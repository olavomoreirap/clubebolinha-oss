package br.com.clubebolinha.arena;

import jakarta.persistence.*;
import java.time.Instant;

/** Uma rodada da noite: um sorteio de times, uma partida. skipped = a partida não aconteceu. */
@Entity
@Table(name = "arena_rounds")
public class ArenaRound {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "night_id", nullable = false)
    private Long nightId;

    @Column(nullable = false)
    private int number;

    @Column(name = "drawn_at", nullable = false)
    private Instant drawnAt;

    @Column(nullable = false)
    private boolean skipped;

    protected ArenaRound() {
    }

    public ArenaRound(Long nightId, int number, Instant drawnAt) {
        this.nightId = nightId;
        this.number = number;
        this.drawnAt = drawnAt;
    }

    public Long getId() { return id; }
    public Long getNightId() { return nightId; }
    public int getNumber() { return number; }
    public Instant getDrawnAt() { return drawnAt; }
    public boolean isSkipped() { return skipped; }
    public void skip() { this.skipped = true; }
}
