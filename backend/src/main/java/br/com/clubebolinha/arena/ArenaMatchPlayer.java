package br.com.clubebolinha.arena;

import jakarta.persistence.*;

/** Linha de um jogador da noite numa partida de Arena (colocação, campeão, K/D/A, dano, cura e build). */
@Entity
@Table(name = "arena_match_players")
public class ArenaMatchPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "match_id", nullable = false)
    private Long matchId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "subteam_id")
    private Integer subteamId;

    private Integer placement;

    @Column(nullable = false, length = 40)
    private String champion;

    private int kills;
    private int deaths;
    private int assists;
    private Integer damage;
    private Integer healing;

    @Column(name = "heal_teammates")
    private Integer healTeammates;

    @Column(name = "shield_teammates")
    private Integer shieldTeammates;

    @Column(length = 60)
    private String items;

    @Column(length = 40)
    private String augments;

    protected ArenaMatchPlayer() {
    }

    public ArenaMatchPlayer(Long matchId, Long userId, Integer subteamId, Integer placement, String champion, int kills,
                            int deaths, int assists, Integer damage, Integer healing, Integer healTeammates, Integer shieldTeammates, String items,
                            String augments) {
        this.matchId = matchId;
        this.userId = userId;
        this.subteamId = subteamId;
        this.placement = placement;
        this.champion = champion;
        this.kills = kills;
        this.deaths = deaths;
        this.assists = assists;
        this.damage = damage;
        this.healing = healing;
        this.healTeammates = healTeammates;
        this.shieldTeammates = shieldTeammates;
        this.items = items;
        this.augments = augments;
    }

    public Long getMatchId() { return matchId; }
    public Long getUserId() { return userId; }
    public Integer getSubteamId() { return subteamId; }
    public Integer getPlacement() { return placement; }
    public String getChampion() { return champion; }
    public int getKills() { return kills; }
    public int getDeaths() { return deaths; }
    public int getAssists() { return assists; }
    public Integer getDamage() { return damage; }
    public Integer getHealing() { return healing; }
    public Integer getHealTeammates() { return healTeammates; }
    public Integer getShieldTeammates() { return shieldTeammates; }
    public String getItems() { return items; }
    public String getAugments() { return augments; }
}
