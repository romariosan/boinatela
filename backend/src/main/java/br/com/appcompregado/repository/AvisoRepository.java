package br.com.appcompregado.repository;

import br.com.appcompregado.domain.Aviso;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AvisoRepository extends JpaRepository<Aviso, Long> {

    boolean existsByWhatsappAndAnuncioIdAndAlertaId(String whatsapp, Long anuncioId, Long alertaId);

    Optional<Aviso> findByWhatsappAndAnuncioIdAndAlertaId(String whatsapp, Long anuncioId, Long alertaId);

    List<Aviso> findTop50ByWhatsappOrderByCriadaEmDesc(String whatsapp);

    long countByWhatsappAndLidoFalse(String whatsapp);

    Optional<Aviso> findByIdAndWhatsapp(Long id, String whatsapp);

    @Modifying(flushAutomatically = true)
    @Query("delete from Aviso a where a.whatsapp in :numeros")
    int deleteByWhatsappIn(@Param("numeros") Collection<String> numeros);

    @Modifying(flushAutomatically = true)
    @Query("delete from Aviso a where a.anuncioId in :anuncios")
    int deleteByAnuncioIdIn(@Param("anuncios") Collection<Long> anuncios);
}
