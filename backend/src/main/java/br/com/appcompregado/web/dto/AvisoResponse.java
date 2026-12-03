package br.com.appcompregado.web.dto;

import br.com.appcompregado.domain.Aviso;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AvisoResponse(
        Long id,
        Long anuncioId,
        Long alertaId,
        String titulo,
        String cidade,
        BigDecimal preco,
        String foto,
        boolean lido,
        LocalDateTime criadaEm) {

    public static AvisoResponse from(Aviso aviso) {
        return new AvisoResponse(
                aviso.getId(),
                aviso.getAnuncioId(),
                aviso.getAlertaId(),
                aviso.getTitulo(),
                aviso.getCidade(),
                aviso.getPreco(),
                aviso.getFoto(),
                aviso.isLido(),
                aviso.getCriadaEm());
    }
}
