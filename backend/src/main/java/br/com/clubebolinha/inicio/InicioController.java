package br.com.clubebolinha.inicio;

import br.com.clubebolinha.arena.ArenaCloseJob;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inicio")
class InicioController {

    private final InicioService service;

    private final ArenaCloseJob closer;

    InicioController(InicioService service, ArenaCloseJob closer) {
        this.service = service;
        this.closer = closer;
    }

    /** Tudo o que o painel /inicio mostra, numa chamada só. */
    @GetMapping
    InicioService.Inicio get(Principal me) {
        closer.closeOnView();
        return service.inicio(me.getName(), java.time.Instant.now());
    }
}
