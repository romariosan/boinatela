package br.com.appcompregado.repository;

import br.com.appcompregado.domain.Aviso;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvisoRepository extends JpaRepository<Aviso, Long> {

    boolean existsByWhatsappAndAnuncioIdAndAlertaId(String whatsapp, Long anuncioId, Long alertaId);

    Optional<Aviso> findByWhatsappAndAnuncioIdAndAlertaId(String whatsapp, Long anuncioId, Long alertaId);

    List<Aviso> findTop50ByWhatsappOrderByCriadaEmDesc(String whatsapp);

    long countByWhatsappAndLidoFalse(String whatsapp);

    Optional<Aviso> findByIdAndWhatsapp(Long id, String whatsapp);
}
