package br.com.clubebolinha.series;

import jakarta.persistence.*;
import java.time.Instant;

/** Um jogo da série. Origem MANUAL (lançado por alguém) ou PROGRAMINHA (envio do programinha, com submissionId). */
@Entity
@Table(name = "series_games")
public class SeriesGame {

    public enum Source { MANUAL, PROGRAMINHA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "series_id", nullable = false)
    private Long seriesId;

    @Column(nullable = false)
    private int number;

    @Column(nullable = false, length = 1)
    private String winner;

    @Column(name = "played_at", nullable = false)
    private Instant playedAt = Instant.now();

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Source source = Source.MANUAL;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "submission_id", length = 36)
    private String submissionId;

    @Column(name = "ddragon_version", length = 20)
    private String ddragonVersion;

    protected SeriesGame() {
    }

    public SeriesGame(Long seriesId, int number, String winner, Integer durationSeconds, Source source, Long createdBy) {
        this.seriesId = seriesId;
        this.number = number;
        this.winner = winner;
        this.durationSeconds = durationSeconds;
        this.source = source;
        this.createdBy = createdBy;
    }

    public Long getId() { return id; }
    public String getDdragonVersion() { return ddragonVersion; }
    void setDdragonVersion(String v) { this.ddragonVersion = v; }
    public Long getSeriesId() { return seriesId; }
    public int getNumber() { return number; }
    public String getWinner() { return winner; }
    public Instant getPlayedAt() { return playedAt; }
    public Integer getDurationSeconds() { return durationSeconds; }
    public Source getSource() { return source; }
    public Long getCreatedBy() { return createdBy; }
    public String getSubmissionId() { return submissionId; }
    void setSubmissionId(String submissionId) { this.submissionId = submissionId; }

    public void setNumber(int number) { this.number = number; }
    public void setWinner(String winner) { this.winner = winner; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
}
