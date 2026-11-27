package br.com.appcompregado.web.dto;

import br.com.appcompregado.domain.RadarNovidade;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RadarNovidadeResponse(
        Long id,
        Long anuncioId,
        String titulo,
        String cidade,
        BigDecimal preco,
        String foto,
        boolean visto,
        LocalDateTime criadaEm) {

    public static RadarNovidadeResponse from(RadarNovidade novidade) {
        return new RadarNovidadeResponse(
                novidade.getId(),
                novidade.getAnuncioId(),
                novidade.getTitulo(),
                novidade.getCidade(),
                novidade.getPreco(),
                novidade.getFoto(),
                novidade.isVisto(),
                novidade.getCriadaEm());
    }
}
