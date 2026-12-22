package br.com.clubebolinha.riot.dto;

import java.util.List;

public record MetaDataDto(String dataVersion,
                          String matchId,
                          List<String> participants) {
}
