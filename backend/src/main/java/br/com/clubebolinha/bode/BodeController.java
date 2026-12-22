package br.com.clubebolinha.bode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bode")
class BodeController {

    record VoteRequest(@NotNull Long userId) {
    }

    private final BodeService service;

    BodeController(BodeService service) {
        this.service = service;
    }

    /** A tela consulta enquanto a votação está aberta. */
    @GetMapping("/{id}")
    BodeService.View get(Principal me, @PathVariable Long id) {
        return service.get(me.getName(), id);
    }

    /** Quem vota vem sempre do token; o corpo só diz em quem. */
    @PutMapping("/{id}/voto")
    BodeService.View vote(Principal me, @PathVariable Long id, @Valid @RequestBody VoteRequest req) {
        return service.vote(me.getName(), id, req.userId());
    }
}
