package br.com.clubebolinha.series;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/** Sorteio de times. Sempre ao acaso (sem elo nem nota); o gerador é injetado para dar pra testar. */
public class TeamDrawer {

    public record Teams<T>(List<T> a, List<T> b) {
    }

    private final RandomGenerator random;

    public TeamDrawer(RandomGenerator random) {
        this.random = random;
    }

    /** Exatamente 10 jogadores, sem repetir, viram 5 + 5. */
    public <T> Teams<T> draw(List<T> players) {
        if (players.size() != 10 || players.stream().distinct().count() != 10) {
            throw new IllegalArgumentException("O sorteio precisa de exatamente 10 jogadores diferentes.");
        }
        List<T> shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled, random);
        return new Teams<>(List.copyOf(shuffled.subList(0, 5)), List.copyOf(shuffled.subList(5, 10)));
    }

    /** Embaralha e corta em grupos do mesmo tamanho (ex.: trios da Arena). A quantidade precisa ser múltipla de size. */
    public <T> List<List<T>> drawGroups(List<T> players, int size) {
        if (size < 1 || players.isEmpty() || players.size() % size != 0
                || players.stream().distinct().count() != players.size()) {
            throw new IllegalArgumentException("O sorteio precisa de jogadores diferentes, em múltiplo de " + size + ".");
        }
        List<T> shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled, random);
        List<List<T>> groups = new ArrayList<>();
        for (int i = 0; i < shuffled.size(); i += size) {
            groups.add(List.copyOf(shuffled.subList(i, i + size)));
        }
        return groups;
    }

    /** Tamanhos dos times de uma rodada de Arena (4 a 16): trios, e quem sobrar (1 ou 2) forma o último time. */
    public static List<Integer> teamSizes(int n) {
        if (n < 4 || n > 16) {
            throw new IllegalArgumentException("Uma rodada de Arena precisa de 4 a 16 jogadores.");
        }
        List<Integer> sizes = new ArrayList<>(Collections.nCopies(n / 3, 3));
        if (n % 3 != 0) {
            sizes.add(n % 3);
        }
        return sizes;
    }

    /** Embaralha e corta em trios, com a sobra no último time (ver teamSizes). */
    public <T> List<List<T>> drawTeams(List<T> players) {
        if (players.stream().distinct().count() != players.size()) {
            throw new IllegalArgumentException("O sorteio precisa de jogadores diferentes.");
        }
        List<Integer> sizes = teamSizes(players.size());
        List<T> shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled, random);
        List<List<T>> teams = new ArrayList<>();
        int at = 0;
        for (int size : sizes) {
            teams.add(List.copyOf(shuffled.subList(at, at + size)));
            at += size;
        }
        return teams;
    }
}
