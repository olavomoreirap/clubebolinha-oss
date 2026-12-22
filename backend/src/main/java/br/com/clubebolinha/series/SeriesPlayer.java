package br.com.clubebolinha.series;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "series_players")
public class SeriesPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "series_id", nullable = false)
    private Long seriesId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 1)
    private String team;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt = Instant.now();

    @Column(name = "left_at")
    private Instant leftAt;

    @Column(name = "joined_after_game")
    private Integer joinedAfterGame;

    @Column(name = "left_after_game")
    private Integer leftAfterGame;

    protected SeriesPlayer() {
    }

    public SeriesPlayer(Long seriesId, Long userId, String team) {
        this.seriesId = seriesId;
        this.userId = userId;
        this.team = team;
    }

    /** Entrou no meio da série, depois de afterGame jogos. */
    public static SeriesPlayer substitute(Long seriesId, Long userId, String team, int afterGame) {
        SeriesPlayer p = new SeriesPlayer(seriesId, userId, team);
        p.joinedAfterGame = afterGame;
        return p;
    }

    public void leave(int afterGame) {
        this.leftAt = Instant.now();
        this.leftAfterGame = afterGame;
    }

    public boolean isCurrent() { return leftAt == null; }
    public Integer getJoinedAfterGame() { return joinedAfterGame; }
    public Integer getLeftAfterGame() { return leftAfterGame; }
    public Long getSeriesId() { return seriesId; }
    public Long getUserId() { return userId; }
    public String getTeam() { return team; }
}
