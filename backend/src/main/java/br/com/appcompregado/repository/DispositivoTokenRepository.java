package br.com.appcompregado.repository;

import br.com.appcompregado.domain.DispositivoToken;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DispositivoTokenRepository extends JpaRepository<DispositivoToken, Long> {

    Optional<DispositivoToken> findByToken(String token);

    List<DispositivoToken> findByWhatsapp(String whatsapp);
}
