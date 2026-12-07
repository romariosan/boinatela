package br.com.appcompregado.repository;

import br.com.appcompregado.domain.CadastroPendente;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CadastroPendenteRepository extends JpaRepository<CadastroPendente, Long> {

    Optional<CadastroPendente> findFirstByWhatsappAndUtilizadoFalseOrderByDataCriacaoDesc(String whatsapp);

    Optional<CadastroPendente> findFirstByWhatsappOrderByDataCriacaoDesc(String whatsapp);

    long countByWhatsappAndDataCriacaoAfter(String whatsapp, LocalDateTime desde);

    @Modifying(flushAutomatically = true)
    @Query("delete from CadastroPendente c where c.whatsapp in :numeros")
    int deleteByWhatsappIn(@Param("numeros") Collection<String> numeros);
}
