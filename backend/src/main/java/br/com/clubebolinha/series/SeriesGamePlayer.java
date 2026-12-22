package br.com.clubebolinha.series;

import jakarta.persistence.*;

/** Linha de um jogador num jogo: campeão e K/D/A (CS e nível são opcionais). */
@Entity
@Table(name = "series_game_players")
public class SeriesGamePlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "game_id", nullable = false)
    private Long gameId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 40)
    private String champion;

    @Column(nullable = false)
    private int kills;

    @Column(nullable = false)
    private int deaths;

    @Column(nullable = false)
    private int assists;

    private Integer cs;

    private Integer level;

    @Column(name = "champion_id", length = 40)
    private String championId;

    @Column(length = 100)
    private String items;

    protected SeriesGamePlayer() {
    }

    public SeriesGamePlayer(Long gameId, Long userId, String champion, int kills, int deaths, int assists,
                            Integer cs, Integer level) {
        this.gameId = gameId;
        this.userId = userId;
        this.champion = champion;
        this.kills = kills;
        this.deaths = deaths;
        this.assists = assists;
        this.cs = cs;
        this.level = level;
    }

    public Long getGameId() { return gameId; }
    public Long getUserId() { return userId; }
    public String getChampion() { return champion; }
    public int getKills() { return kills; }
    public int getDeaths() { return deaths; }
    public int getAssists() { return assists; }
    public Integer getCs() { return cs; }
    public Integer getLevel() { return level; }
    public String getChampionId() { return championId; }
    public String getItems() { return items; }

    void setBuild(String championId, String items) {
        this.championId = championId;
        this.items = items;
    }
}
