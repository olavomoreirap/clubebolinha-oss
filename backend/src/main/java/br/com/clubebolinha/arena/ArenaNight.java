package br.com.clubebolinha.arena;

import jakarta.persistence.*;
import java.time.Instant;

/** Noite de Arena. ABERTA vira ENCERRADA (na mão ou depois de 6 h) ou CANCELADA. */
@Entity
@Table(name = "arena_nights")
public class ArenaNight {

    public enum Status { ABERTA, ENCERRADA, CANCELADA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ABERTA;

    @Column(name = "creator_id", nullable = false)
    private Long creatorId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "last_fetched_at")
    private Instant lastFetchedAt;

    @Column(name = "last_fetch_note", length = 300)
    private String lastFetchNote;

    protected ArenaNight() {
    }

    public ArenaNight(Long creatorId) {
        this.creatorId = creatorId;
    }

    public Long getId() { return id; }
    public Status getStatus() { return status; }
    public Long getCreatorId() { return creatorId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getClosedAt() { return closedAt; }
    public Instant getLastFetchedAt() { return lastFetchedAt; }
    public String getLastFetchNote() { return lastFetchNote; }

    public boolean isOpen() { return status == Status.ABERTA; }

    public void finish(Status end, Instant at) {
        this.status = end;
        this.closedAt = at;
    }

    public void fetched(Instant at, String note) {
        this.lastFetchedAt = at;
        this.lastFetchNote = note == null ? null : (note.length() > 300 ? note.substring(0, 300) : note);
    }
}
