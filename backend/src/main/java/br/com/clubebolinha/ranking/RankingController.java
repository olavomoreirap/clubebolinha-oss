package br.com.clubebolinha.ranking;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ranking")
class RankingController {

    private final RankingService service;

    RankingController(RankingService service) {
        this.service = service;
    }

    /** period = "month" (mês corrente em America/Sao_Paulo) ou "all". */
    @GetMapping
    RankingService.Ranking get(@RequestParam(defaultValue = "month") String period) {
        return service.ranking("all".equals(period) ? null : RankingService.currentMonth(java.time.Instant.now()));
    }
}
