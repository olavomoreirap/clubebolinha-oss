package br.com.clubebolinha.series;

import br.com.clubebolinha.discord.DiscordNotifier;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/series")
class SeriesController {

    record CreateRequest(Integer format, @NotNull List<Long> playerIds) {
    }

    record GameRequest(@NotNull String winner, Integer durationSeconds, @NotNull List<SeriesService.PlayerLine> players) {
    }

    record SubstituteRequest(@NotNull Long leavingId, @NotNull Long enteringId) {
    }

    private final SeriesService service;

    private final DiscordNotifier discord;

    SeriesController(SeriesService service, DiscordNotifier discord) {
        this.discord = discord;
        this.service = service;
    }

    @GetMapping
    List<SeriesService.Summary> list() {
        return service.list();
    }

    @PostMapping
    SeriesService.Detail create(Principal me, @Valid @RequestBody CreateRequest req) {
        SeriesService.Detail created = service.create(me.getName(), req.format(), req.playerIds());
        discord.series(created); // o create já fez commit
        return created;
    }

    @GetMapping("/{id}")
    SeriesService.Detail get(Principal me, @PathVariable Long id) {
        return service.get(me.getName(), id);
    }

    @PostMapping("/{id}/finish")
    SeriesService.Detail finish(Principal me, @PathVariable Long id) {
        return service.finish(me.getName(), id);
    }

    @PostMapping("/{id}/substitute")
    SeriesService.Detail substitute(Principal me, @PathVariable Long id, @Valid @RequestBody SubstituteRequest req) {
        return service.substitute(me.getName(), id, req.leavingId(), req.enteringId());
    }

    @PostMapping("/{id}/cancel")
    SeriesService.Detail cancel(Principal me, @PathVariable Long id) {
        return service.cancel(me.getName(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal me, @PathVariable Long id) {
        service.delete(me.getName(), id);
    }

    @PostMapping("/{id}/games")
    SeriesService.Detail addGame(Principal me, @PathVariable Long id, @Valid @RequestBody GameRequest req) {
        return service.recordManual(me.getName(), id, req.winner(), req.durationSeconds(), req.players());
    }

    @PutMapping("/{id}/games/{number}")
    SeriesService.Detail editGame(Principal me, @PathVariable Long id, @PathVariable int number,
                                  @Valid @RequestBody GameRequest req) {
        return service.editGame(me.getName(), id, number, req.winner(), req.durationSeconds(), req.players());
    }

    @DeleteMapping("/{id}/games/{number}")
    SeriesService.Detail deleteGame(Principal me, @PathVariable Long id, @PathVariable int number) {
        return service.deleteGame(me.getName(), id, number);
    }
}
