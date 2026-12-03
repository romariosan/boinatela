package br.com.appcompregado.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RadarRetencaoTest {

    @Test
    void tokenDeVendidoNaoValeParaOutroAnuncio() {
        String token = VendidoToken.assinar("segredo-de-teste", 15L);
        assertThat(token).isNotBlank();
        assertThat(VendidoToken.assinar("segredo-de-teste", 15L)).isEqualTo(token);
        assertThat(VendidoToken.assinar("segredo-de-teste", 16L)).isNotEqualTo(token);
    }
}
