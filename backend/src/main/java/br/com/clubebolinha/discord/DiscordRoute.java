package br.com.clubebolinha.discord;

import java.net.URI;
import org.springframework.stereotype.Component;

/** Para onde o aviso sai de fato. Só existe para os testes trocarem o Discord por um servidor falso. */
@Component
public class DiscordRoute {

    public URI route(URI webhook) {
        return webhook;
    }
}
