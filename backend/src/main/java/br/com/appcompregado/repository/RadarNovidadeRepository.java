package br.com.appcompregado.repository;

import br.com.appcompregado.domain.RadarNovidade;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RadarNovidadeRepository extends JpaRepository<RadarNovidade, Long> {

    boolean existsByWhatsappAndAnuncioId(String whatsapp, Long anuncioId);

    List<RadarNovidade> findTop30ByWhatsappOrderByCriadaEmDesc(String whatsapp);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RadarNovidade n set n.visto = true
            where n.whatsapp = :whatsapp and n.visto = false
            """)
    int marcarVistas(@Param("whatsapp") String whatsapp);
}
