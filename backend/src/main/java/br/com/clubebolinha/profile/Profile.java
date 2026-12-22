package br.com.clubebolinha.profile;

import jakarta.persistence.*;

/** Perfil 1:1 com a conta (a chave é o id do usuário). */
@Entity
@Table(name = "profiles")
public class Profile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(length = 24)
    private String nickname;

    @Column(unique = true)
    private String puuid;

    @Column(name = "game_name")
    private String gameName;

    @Column(name = "tag_line")
    private String tagLine;

    @Column(name = "show_in_ranking", nullable = false)
    private boolean showInRanking = false;

    @Column(name = "profile_icon_id")
    private Integer profileIconId;

    @Column(name = "summoner_level")
    private Integer summonerLevel;

    @Column(name = "summoner_synced_at")
    private java.time.Instant summonerSyncedAt;

    @Column(name = "discord_id", unique = true, length = 20)
    private String discordId;

    protected Profile() {
    }

    public Profile(Long userId) {
        this.userId = userId;
    }

    public Long getUserId() { return userId; }
    public String getNickname() { return nickname; }
    public String getPuuid() { return puuid; }
    public String getGameName() { return gameName; }
    public String getTagLine() { return tagLine; }
    public boolean isShowInRanking() { return showInRanking; }
    public String getDiscordId() { return discordId; }
    public void setDiscordId(String discordId) { this.discordId = discordId; }
    public Integer getProfileIconId() { return profileIconId; }
    public Integer getSummonerLevel() { return summonerLevel; }
    public java.time.Instant getSummonerSyncedAt() { return summonerSyncedAt; }

    public void setSummoner(Integer profileIconId, Integer summonerLevel, java.time.Instant at) {
        this.profileIconId = profileIconId;
        this.summonerLevel = summonerLevel;
        this.summonerSyncedAt = at;
    }

    public void setNickname(String nickname) { this.nickname = nickname; }
    public void setShowInRanking(boolean showInRanking) { this.showInRanking = showInRanking; }

    public void linkRiot(String puuid, String gameName, String tagLine) {
        if (puuid == null || !puuid.equals(this.puuid)) {
            setSummoner(null, null, null); // outro Riot ID: o ícone do anterior não vale
        }
        this.puuid = puuid;
        this.gameName = gameName;
        this.tagLine = tagLine;
    }

    public void unlinkRiot() {
        linkRiot(null, null, null);
    }
}
