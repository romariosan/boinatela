package br.com.appcompregado.web.dto;

import br.com.appcompregado.domain.enums.Aptidao;
import br.com.appcompregado.domain.enums.CategoriaAnimal;
import br.com.appcompregado.domain.enums.Raca;
import br.com.appcompregado.domain.enums.TipoVenda;
import java.math.BigDecimal;

/** Novo anúncio criado pelo administrador. A conta admin fica como vendedora. */
public record AdminAnuncioCriarRequest(
        String titulo,
        String descricao,
        BigDecimal preco,
        String cidade,
        Integer quantidade,
        CategoriaAnimal categoriaAnimal,
        Aptidao aptidao,
        Raca raca,
        TipoVenda tipoVenda,
        String whatsapp,
        String urlFoto) {
}
