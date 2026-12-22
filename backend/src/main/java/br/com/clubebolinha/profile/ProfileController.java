package br.com.clubebolinha.profile;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import br.com.clubebolinha.ranking.AchievementService;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class ProfileController {

    record ProfileView(String nickname, String gameName, String tagLine, boolean showInRanking, Integer profileIconId,
                       Integer summonerLevel, List<AchievementService.Total> achievements, String discordId) {
        static ProfileView of(Profile p, List<AchievementService.Total> achievements) {
            return new ProfileView(p.getNickname(), p.getGameName(), p.getTagLine(), p.isShowInRanking(),
                    p.getProfileIconId(), p.getSummonerLevel(), achievements,
                    p.getDiscordId());
        }
    }

    record UpdateRequest(@Size(max = 24) String nickname, boolean showInRanking) {
    }

    record DiscordIdRequest(@Size(max = 40) String discordId) {
    }

    record RiotIdRequest(@NotBlank @Size(max = 40) String riotId) {
    }

    private final ProfileService service;
    private final AchievementService achievements;

    ProfileController(ProfileService service, AchievementService achievements) {
        this.service = service;
        this.achievements = achievements;
    }

    @GetMapping("/profile")
    ProfileView get(Principal me) {
        return view(service.getFresh(me.getName()));
    }

    @PutMapping("/profile")
    ProfileView update(Principal me, @Valid @RequestBody UpdateRequest req) {
        return view(service.update(me.getName(), req.nickname(), req.showInRanking()));
    }

    @PutMapping("/profile/discord-id")
    ProfileView discord(Principal me, @Valid @RequestBody DiscordIdRequest req) {
        return view(service.setMyDiscordId(me.getName(), req.discordId()));
    }

    @PutMapping("/profile/riot-id")
    ProfileView link(Principal me, @Valid @RequestBody RiotIdRequest req) {
        return view(service.linkRiotId(me.getName(), req.riotId()));
    }

    @DeleteMapping("/profile/riot-id")
    ProfileView unlink(Principal me) {
        return view(service.unlinkRiotId(me.getName()));
    }

    private ProfileView view(Profile p) {
        return ProfileView.of(p, achievements.totals(p.getUserId()));
    }

    @GetMapping("/players")
    List<ProfileService.ListedPlayer> players() {
        return service.listedPlayers();
    }
}
