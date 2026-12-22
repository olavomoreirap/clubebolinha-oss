package br.com.clubebolinha.series;

import java.util.List;

/**
 * Placar final de uma partida lido da Live Client Data API, já sem o resto do allgamedata.
 * result é o do GameEnd visto por quem enviou (senderRiotId): Win ou Lose.
 */
public record LiveGame(String submissionId, String gameMode, String result, String senderRiotId, Integer durationSeconds,
                       List<Player> players) {

    /** side é ORDER ou CHAOS. riotId é nome#tag como veio. */
    public record Player(String riotId, String side, String champion, String rawChampion, int kills, int deaths, int assists,
                         Integer cs, Integer level, List<Item> items) {
    }

    /** Item final do slot (0 a 6) com a quantidade; itemId é o id do Data Dragon (alguns itens do Mayhem não existem lá). */
    public record Item(int slot, int itemId, int count) {
    }

    /** O que o programinha recebe de volta. duplicate = esse jogo já estava registrado. */
    public record Outcome(Long seriesId, int gameNumber, String winner, boolean duplicate, int winsA, int winsB,
                          String seriesStatus) {
    }
}
