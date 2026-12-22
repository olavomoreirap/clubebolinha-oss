package br.com.clubebolinha.programinha;

import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.series.LiveGame;
import br.com.clubebolinha.series.SeriesService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api")
class ProgramController {

    /** O allgamedata cru passa fácil de 100 KB com 10 jogadores; 1 MB sobra. */
    static final int MAX_BODY = 1024 * 1024;

    private final ProgramKeyService keys;
    private final SeriesService series;
    private final JsonMapper json = JsonMapper.builder().build();

    ProgramController(ProgramKeyService keys, SeriesService series) {
        this.keys = keys;
        this.series = series;
    }

    @GetMapping("/profile/programinha-key")
    ProgramKeyService.Status status(Principal me) {
        return keys.status(me.getName());
    }

    @PostMapping("/profile/programinha-key")
    ProgramKeyService.Created generate(Principal me) {
        return keys.generate(me.getName());
    }

    @DeleteMapping("/profile/programinha-key")
    ResponseEntity<Void> revoke(Principal me) {
        keys.revoke(me.getName());
        return ResponseEntity.noContent().build();
    }

    /** Rota do programinha (autenticada pela chave, não pelo JWT). */
    @PostMapping("/ingest/game")
    ResponseEntity<LiveGame.Outcome> ingest(Authentication auth, HttpServletRequest req) throws IOException {
        if (req.getContentLengthLong() > MAX_BODY) {
            throw tooLarge();
        }
        byte[] body;
        try (InputStream in = req.getInputStream()) {
            body = in.readNBytes(MAX_BODY + 1);
        }
        if (body.length > MAX_BODY) {
            throw tooLarge();
        }
        JsonNode root;
        try {
            root = json.readTree(body);
        } catch (JacksonException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "O corpo precisa ser JSON.");
        }
        LiveGame live = LiveClientParser.parse(root);
        Long senderId = (Long) auth.getPrincipal();
        LiveGame.Outcome out = series.ingest(senderId, live);
        return ResponseEntity.status(out.duplicate() ? HttpStatus.OK : HttpStatus.CREATED).body(out);
    }

    private static ApiException tooLarge() {
        return new ApiException(HttpStatus.valueOf(413), "Envio grande demais (limite de 1 MB).");
    }
}
