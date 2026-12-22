package br.com.clubebolinha.profile;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Uma vez por dia atualiza o ícone dos vinculados que ninguém abriu o perfil (a Riot fora do ar só adia). */
@Component
class SummonerRefreshJob {

    private final ProfileService profiles;

    SummonerRefreshJob(ProfileService profiles) {
        this.profiles = profiles;
    }

    @Scheduled(cron = "${app.summoner.refresh-cron:0 30 4 * * *}")
    void run() {
        profiles.refreshAllStale();
    }
}
