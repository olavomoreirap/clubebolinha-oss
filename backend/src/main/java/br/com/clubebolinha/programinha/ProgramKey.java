package br.com.clubebolinha.programinha;

import jakarta.persistence.*;
import java.time.Instant;

/** Chave do programinha de uma conta. Só o hash SHA-256 (hex) fica no banco. */
@Entity
@Table(name = "programinha_keys")
class ProgramKey {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "key_hash", nullable = false, length = 64)
    private String keyHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    protected ProgramKey() {
    }

    ProgramKey(Long userId, String keyHash) {
        this.userId = userId;
        this.keyHash = keyHash;
    }

    Long getUserId() { return userId; }
    String getKeyHash() { return keyHash; }
    Instant getCreatedAt() { return createdAt; }
    Instant getLastUsedAt() { return lastUsedAt; }

    void replace(String keyHash) {
        this.keyHash = keyHash;
        this.createdAt = Instant.now();
        this.lastUsedAt = null;
    }

    void touch() { this.lastUsedAt = Instant.now(); }
}
