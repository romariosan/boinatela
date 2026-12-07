package br.com.appcompregado.repository;

import br.com.appcompregado.domain.AlertaBusca;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertaBuscaRepository extends JpaRepository<AlertaBusca, Long> {

    Optional<AlertaBusca> findByWhatsappAndRacaAndCategoriaPilarAndCidadeAndAtivoTrue(
            String whatsapp, String raca, String categoriaPilar, String cidade);

    Optional<AlertaBusca> findByWhatsappAndRacaAndCategoriaPilarAndCidade(
            String whatsapp, String raca, String categoriaPilar, String cidade);

    List<AlertaBusca> findByWhatsappOrderByDataCriacaoDesc(String whatsapp);

    long countByWhatsappAndAtivoTrue(String whatsapp);

    long countByWhatsapp(String whatsapp);

    @Modifying(flushAutomatically = true)
    @Query("delete from AlertaBusca a where a.whatsapp in :numeros")
    int deleteByWhatsappIn(@Param("numeros") Collection<String> numeros);

    /**
     * Cidade em branco casa com qualquer anúncio. Sigla de 2 letras casa com o sufixo " - UF".
     * Município ("Cidade - UF", inclusive "Goiás - GO") casa só por igualdade.
     * Frases antigas sem município continuam valendo para qualquer cidade.
     */
    @Query("""
            SELECT a FROM AlertaBusca a
            WHERE a.ativo = true
              AND (a.raca = '' OR LOWER(a.raca) = LOWER(:raca))
              AND (
                a.cidade = ''
                OR LOWER(a.cidade) = LOWER(:cidade)
                OR (
                  LENGTH(a.cidade) = 2
                  AND LOWER(:cidade) LIKE CONCAT('% - ', LOWER(a.cidade))
                )
                OR LOWER(a.cidade) IN (
                  'entorno', 'entorno do df', 'entorno df',
                  'todo o estado', 'todas as cidades', 'qualquer cidade'
                )
              )
              AND (a.categoriaPilar = '' OR LOWER(a.categoriaPilar) = LOWER(:categoria))
              AND (a.raca <> '' OR a.cidade <> '' OR a.categoriaPilar <> '')
            """)
    List<AlertaBusca> combinar(
            @Param("raca") String raca,
            @Param("cidade") String cidade,
            @Param("categoria") String categoria);
}
