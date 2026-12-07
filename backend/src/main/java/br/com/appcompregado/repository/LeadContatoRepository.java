package br.com.appcompregado.repository;

import br.com.appcompregado.domain.LeadContato;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LeadContatoRepository extends JpaRepository<LeadContato, Long> {

    long countByAnuncioId(Long anuncioId);

    void deleteByAnuncioId(Long anuncioId);

    @Modifying(flushAutomatically = true)
    @Query("delete from LeadContato l where l.whatsapp in :numeros")
    int deleteByWhatsappIn(@Param("numeros") Collection<String> numeros);

    @Modifying(flushAutomatically = true)
    @Query("delete from LeadContato l where l.anuncio.id in :anuncios")
    int deleteByAnuncioIdIn(@Param("anuncios") Collection<Long> anuncios);
}
