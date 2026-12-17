package br.com.appcompregado.service;

import br.com.appcompregado.domain.enums.Aptidao;
import br.com.appcompregado.domain.enums.CategoriaAnimal;
import br.com.appcompregado.domain.enums.Raca;
import br.com.appcompregado.web.dto.AnuncioResponse;
import br.com.appcompregado.web.dto.CategoriaEstoqueResponse;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cache curto da vitrine pública. Qualquer gravação de anúncio limpa tudo no commit,
 * então quem acabou de publicar vê o lote no próximo GET. Com a chave em 0, vira passagem direta.
 */
@Component
public class VitrineCache {

    private static final String UNICO = "vitrine";

    private final Cache<String, List<AnuncioResponse>> listas;
    private final Cache<Long, AnuncioResponse> detalhes;
    private final Cache<String, List<CategoriaEstoqueResponse>> categorias;
    private final Cache<String, List<String>> cidades;

    public VitrineCache(@Value("${compregado.vitrine.cache-segundos:20}") long segundos) {
        if (segundos <= 0) {
            this.listas = null;
            this.detalhes = null;
            this.categorias = null;
            this.cidades = null;
            return;
        }
        this.listas = Caffeine.newBuilder()
                .maximumSize(300)
                .expireAfterWrite(Duration.ofSeconds(segundos))
                .build();
        this.detalhes = Caffeine.newBuilder()
                .maximumSize(500)
                .expireAfterWrite(Duration.ofSeconds(segundos))
                .build();
        this.categorias = Caffeine.newBuilder()
                .maximumSize(1)
                .expireAfterWrite(Duration.ofSeconds(segundos))
                .build();
        this.cidades = Caffeine.newBuilder()
                .maximumSize(1)
                .expireAfterWrite(Duration.ofSeconds(segundos))
                .build();
    }

    public List<AnuncioResponse> listar(
            String q,
            String cidade,
            String uf,
            CategoriaAnimal categoria,
            Aptidao aptidao,
            Raca raca,
            Supplier<List<AnuncioResponse>> carga) {
        if (listas == null) {
            return carga.get();
        }
        return listas.get(chave(q, cidade, uf, categoria, aptidao, raca), k -> List.copyOf(carga.get()));
    }

    public AnuncioResponse detalhe(Long id, Supplier<AnuncioResponse> carga) {
        if (detalhes == null) {
            return carga.get();
        }
        return detalhes.get(id, k -> carga.get());
    }

    public List<CategoriaEstoqueResponse> categorias(Supplier<List<CategoriaEstoqueResponse>> carga) {
        if (categorias == null) {
            return carga.get();
        }
        return categorias.get(UNICO, k -> List.copyOf(carga.get()));
    }

    public List<String> cidades(Supplier<List<String>> carga) {
        if (cidades == null) {
            return carga.get();
        }
        return cidades.get(UNICO, k -> List.copyOf(carga.get()));
    }

    public void limpar() {
        if (listas != null) {
            listas.invalidateAll();
        }
        if (detalhes != null) {
            detalhes.invalidateAll();
        }
        if (categorias != null) {
            categorias.invalidateAll();
        }
        if (cidades != null) {
            cidades.invalidateAll();
        }
    }

    static String chave(
            String q, String cidade, String uf, CategoriaAnimal categoria, Aptidao aptidao, Raca raca) {
        return String.join(
                "\0",
                texto(q),
                texto(cidade),
                texto(uf),
                categoria == null ? "" : categoria.name(),
                aptidao == null ? "" : aptidao.name(),
                raca == null ? "" : raca.name());
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
    }
}
