package br.com.clubebolinha.ddragon;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Versão e nomes (pt_BR) para o front montar os ícones. Vazio (version null) se o Data Dragon estiver fora. */
@RestController
@RequestMapping("/api/ddragon")
class DataDragonController {

    private final DataDragon dragon;

    DataDragonController(DataDragon dragon) {
        this.dragon = dragon;
    }

    @GetMapping
    DataDragon.Catalog catalog() {
        return dragon.catalog();
    }
}
