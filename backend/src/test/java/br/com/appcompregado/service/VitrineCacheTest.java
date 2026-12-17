package br.com.appcompregado.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.appcompregado.domain.enums.CategoriaAnimal;
import br.com.appcompregado.web.dto.AnuncioResponse;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class VitrineCacheTest {

    @Test
    void segundaLeituraNaoRecarregaELimparVoltaAoBanco() {
        VitrineCache cache = new VitrineCache(20);
        AtomicInteger cargas = new AtomicInteger();

        List<AnuncioResponse> primeira = cache.listar(null, null, null, null, null, null, () -> {
            cargas.incrementAndGet();
            return List.of();
        });
        List<AnuncioResponse> segunda = cache.listar("  ", null, null, null, null, null, () -> {
            cargas.incrementAndGet();
            return List.of();
        });

        assertThat(primeira).isEmpty();
        assertThat(segunda).isSameAs(primeira);
        assertThat(cargas).hasValue(1);

        cache.limpar();
        cache.listar(null, null, null, CategoriaAnimal.BEZERRO, null, null, () -> {
            cargas.incrementAndGet();
            return List.of();
        });
        cache.listar(null, null, null, null, null, null, () -> {
            cargas.incrementAndGet();
            return List.of();
        });
        assertThat(cargas).hasValue(3);
    }

    @Test
    void zeroSegundosNaoGuarda() {
        VitrineCache cache = new VitrineCache(0);
        AtomicInteger cargas = new AtomicInteger();
        cache.listar(null, null, null, null, null, null, () -> {
            cargas.incrementAndGet();
            return List.of();
        });
        cache.listar(null, null, null, null, null, null, () -> {
            cargas.incrementAndGet();
            return List.of();
        });
        assertThat(cargas).hasValue(2);
    }
}
