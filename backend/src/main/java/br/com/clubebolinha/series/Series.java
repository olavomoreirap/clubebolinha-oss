package br.com.clubebolinha.series;

import jakarta.persistence.*;
import java.time.Instant;

/** Série de ARAM Mayhem entre dois times fixos. ABERTA vira ENCERRADA (alguém chegou à maioria), ENCERRADA_ANTES (fechada na mão, com o placar que estava) ou CANCELADA. */
@Entity
@Table(name = "series")
public class Series {

    public enum Status { ABERTA, ENCERRADA, ENCERRADA_ANTES, CANCELADA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private int format;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ABERTA;

    @Column(name = "creator_id", nullable = false)
    private Long creatorId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "closed_at")
    private Instant closedAt;

    protected Series() {
    }

    public Series(int format, Long creatorId) {
        this.format = format;
        this.creatorId = creatorId;
    }

    public Long getId() { return id; }
    public int getFormat() { return format; }
    public Status getStatus() { return status; }
    public Long getCreatorId() { return creatorId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getClosedAt() { return closedAt; }

    /** Vitórias necessárias: MD1 = 1, MD3 = 2, MD5 = 3. */
    public int winsNeeded() {
        return format / 2 + 1;
    }

    public void reopen() {
        this.status = Status.ABERTA;
        this.closedAt = null;
    }

    public void finish(Status end) {
        this.status = end;
        this.closedAt = Instant.now();
    }
}
