package br.com.clubebolinha.arena;

import br.com.clubebolinha.discord.DiscordNotifier;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/arena")
class ArenaController {

    record CreateRequest(@NotNull List<Long> playerIds) {
    }

    record SubstituteRequest(@NotNull Long leavingId, @NotNull Long enteringId) {
    }

    record PlayerRequest(@NotNull Long userId) {
    }

    private final ArenaService service;
    private final ArenaFetcher fetcher;

    private final ArenaCloseJob closer;

    private final DiscordNotifier discord;

    ArenaController(ArenaService service, ArenaFetcher fetcher, ArenaCloseJob closer, DiscordNotifier discord) {
        this.discord = discord;
        this.service = service;
        this.fetcher = fetcher;
        this.closer = closer;
    }

    @GetMapping
    List<ArenaService.Summary> list() {
        closer.closeOnView();
        return service.list();
    }

    @PostMapping
    ArenaService.Detail create(Principal me, @Valid @RequestBody CreateRequest req) {
        return announce(service.create(me.getName(), req.playerIds()));
    }

    @GetMapping("/{id}")
    ArenaService.Detail get(Principal me, @PathVariable Long id) {
        closer.closeOnView();
        return service.get(me.getName(), id);
    }

    @PostMapping("/{id}/fetch")
    ArenaService.Detail fetch(Principal me, @PathVariable Long id) {
        service.prepareFetch(me.getName(), id);
        fetcher.fetch(id, Instant.now());
        return service.get(me.getName(), id);
    }

    @PostMapping("/{id}/close")
    ArenaService.Detail close(Principal me, @PathVariable Long id) {
        service.prepareClose(me.getName(), id);
        Instant now = Instant.now();
        fetcher.closeWithFinalFetch(id, now, now);
        return service.get(me.getName(), id);
    }

    @PostMapping("/{id}/cancel")
    ArenaService.Detail cancel(Principal me, @PathVariable Long id) {
        return service.cancel(me.getName(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal me, @PathVariable Long id) {
        service.delete(me.getName(), id);
    }

    @PostMapping("/{id}/substitute")
    ArenaService.Detail substitute(Principal me, @PathVariable Long id, @Valid @RequestBody SubstituteRequest req) {
        return service.substitute(me.getName(), id, req.leavingId(), req.enteringId());
    }

    @PostMapping("/{id}/rounds")
    ArenaService.Detail drawNext(Principal me, @PathVariable Long id) {
        return announce(service.drawNext(me.getName(), id));
    }

    @PostMapping("/{id}/rounds/skip")
    ArenaService.Detail skipRound(Principal me, @PathVariable Long id) {
        return service.skipRound(me.getName(), id);
    }

    @PostMapping("/{id}/players")
    ArenaService.Detail addPlayer(Principal me, @PathVariable Long id, @Valid @RequestBody PlayerRequest req) {
        return service.addPlayer(me.getName(), id, req.userId());
    }

    @DeleteMapping("/{id}/players/{userId}")
    ArenaService.Detail removePlayer(Principal me, @PathVariable Long id, @PathVariable Long userId) {
        return service.removePlayer(me.getName(), id, userId);
    }

    /** Chamado com o sorteio já gravado (o service fez commit). */
    private ArenaService.Detail announce(ArenaService.Detail night) {
        discord.arenaRound(night);
        return night;
    }
}
