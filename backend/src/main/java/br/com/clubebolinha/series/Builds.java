package br.com.clubebolinha.series;

import java.util.ArrayList;
import java.util.List;

/**
 * Itens finais por slot, guardados como texto: um campo por slot (0 a 6) no formato "id:quantidade", vazio quando
 * o slot não tem item (ex.: "3124:1,3006:1,,,,,220013:2"). Só ids: nome e imagem vêm do Data Dragon na hora de exibir.
 */
final class Builds {

    static final int SLOTS = 7;

    private Builds() {
    }

    /** Texto para o banco, ou null quando não há nenhum item (jogo à mão, ou jogador sem build). */
    static String encode(List<LiveGame.Item> items) {
        if (items == null || items.isEmpty()) {
            return null;
        }
        String[] slots = new String[SLOTS];
        for (LiveGame.Item i : items) {
            if (i.slot() >= 0 && i.slot() < SLOTS && i.itemId() > 0) {
                slots[i.slot()] = i.itemId() + ":" + Math.max(1, i.count());
            }
        }
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        for (int s = 0; s < SLOTS; s++) {
            if (s > 0) {
                sb.append(',');
            }
            if (slots[s] != null) {
                sb.append(slots[s]);
                any = true;
            }
        }
        return any ? sb.toString() : null;
    }

    /** Sempre 7 posições; null = slot vazio. Texto ausente ou torto vira tudo vazio, nunca erro. */
    static List<SeriesService.ItemView> decode(String text) {
        List<SeriesService.ItemView> out = new ArrayList<>(SLOTS);
        String[] parts = text == null ? new String[0] : text.split(",", -1);
        for (int s = 0; s < SLOTS; s++) {
            SeriesService.ItemView v = null;
            if (s < parts.length && !parts[s].isBlank()) {
                String[] f = parts[s].split(":");
                try {
                    v = new SeriesService.ItemView(Integer.parseInt(f[0].trim()), f.length > 1 ? Integer.parseInt(f[1].trim()) : 1);
                } catch (NumberFormatException e) {
                    v = null;
                }
            }
            out.add(v);
        }
        return out;
    }
}
