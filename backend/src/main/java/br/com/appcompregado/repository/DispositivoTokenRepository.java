package br.com.appcompregado.repository;

import br.com.appcompregado.domain.DispositivoToken;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DispositivoTokenRepository extends JpaRepository<DispositivoToken, Long> {

    Optional<DispositivoToken> findByToken(String token);

    List<DispositivoToken> findByWhatsapp(String whatsapp);

    @Modifying(flushAutomatically = true)
    @Query("delete from DispositivoToken d where d.whatsapp in :numeros")
    int deleteByWhatsappIn(@Param("numeros") Collection<String> numeros);
}
