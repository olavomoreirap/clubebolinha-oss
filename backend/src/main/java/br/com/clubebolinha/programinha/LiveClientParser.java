package br.com.clubebolinha.programinha;

import br.com.clubebolinha.config.ApiException;
import br.com.clubebolinha.series.LiveGame;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

/**
 * Lê o envio do programinha: { submissionId, result, allgamedata }. Do allgamedata só tira o que vira jogo
 * (modo, duração, activePlayer e as linhas dos jogadores); o JSON cru não é guardado.
 */
final class LiveClientParser {

    private LiveClientParser() {
    }

    static LiveGame parse(JsonNode root) {
        String submissionId = text(root.path("submissionId"));
        try {
            submissionId = UUID.fromString(submissionId).toString();
        } catch (IllegalArgumentException e) {
            throw bad("submissionId precisa ser um UUID (um por partida).");
        }
        JsonNode data = root.path("allgamedata");
        if (!data.isObject()) {
            throw bad("Faltou o allgamedata da Live Client.");
        }
        String result = text(root.path("result"));
        if (result.isEmpty()) {
            for (JsonNode e : data.path("events").path("Events")) {
                if ("GameEnd".equals(text(e.path("EventName")))) {
                    result = text(e.path("Result"));
                }
            }
        }
        result = switch (result.toLowerCase(Locale.ROOT)) {
            case "win" -> "Win";
            case "lose" -> "Lose";
            default -> throw bad("result precisa ser Win ou Lose (o Result do evento GameEnd).");
        };
        JsonNode gd = data.path("gameData");
        double gameTime = gd.path("gameTime").asDouble(-1);
        Integer duration = gameTime >= 0 ? (int) Math.round(gameTime) : null;

        List<LiveGame.Player> players = new ArrayList<>();
        for (JsonNode p : data.path("allPlayers")) {
            if (p.path("isBot").asBoolean(false)) {
                throw bad("Jogo com bot não conta.");
            }
            String side = text(p.path("team")).toUpperCase(Locale.ROOT);
            if (!side.equals("ORDER") && !side.equals("CHAOS")) {
                throw bad("Jogador sem lado ORDER/CHAOS no allgamedata.");
            }
            JsonNode sc = p.path("scores");
            players.add(new LiveGame.Player(riotId(p), side, text(p.path("championName")), text(p.path("rawChampionName")),
                    sc.path("kills").asInt(0), sc.path("deaths").asInt(0), sc.path("assists").asInt(0),
                    sc.has("creepScore") ? sc.path("creepScore").asInt(0) : null,
                    p.has("level") ? p.path("level").asInt(0) : null, items(p.path("items"))));
        }
        return new LiveGame(submissionId, text(gd.path("gameMode")), result, riotId(data.path("activePlayer")), duration,
                players);
    }

    /** Itens finais por slot (0 a 6). Slot fora disso ou item sem id é ignorado; não inventa nada que não veio. */
    private static List<LiveGame.Item> items(JsonNode arr) {
        List<LiveGame.Item> out = new ArrayList<>();
        for (JsonNode i : arr) {
            int slot = i.path("slot").asInt(-1);
            int id = i.path("itemID").asInt(0);
            if (slot >= 0 && slot <= 6 && id > 0) {
                out.add(new LiveGame.Item(slot, id, Math.max(1, i.path("count").asInt(1))));
            }
        }
        return out;
    }

    /** riotIdGameName#riotIdTagLine; cai para riotId e, por último, summonerName. */
    private static String riotId(JsonNode p) {
        String name = text(p.path("riotIdGameName"));
        String tag = text(p.path("riotIdTagLine"));
        if (!name.isEmpty() && !tag.isEmpty()) {
            return name + "#" + tag;
        }
        String riotId = text(p.path("riotId"));
        return riotId.isEmpty() ? text(p.path("summonerName")) : riotId;
    }

    private static String text(JsonNode n) {
        return n.isString() ? n.asString().trim() : "";
    }

    private static ApiException bad(String msg) {
        return new ApiException(HttpStatus.BAD_REQUEST, msg);
    }
}
