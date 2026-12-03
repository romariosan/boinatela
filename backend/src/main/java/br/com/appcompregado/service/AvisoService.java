package br.com.appcompregado.service;

import br.com.appcompregado.domain.Anuncio;
import br.com.appcompregado.domain.AlertaBusca;
import br.com.appcompregado.domain.Aviso;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.repository.AnuncioRepository;
import br.com.appcompregado.repository.AvisoRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AvisoService {

    private final AvisoRepository avisos;
    private final AnuncioRepository anuncios;

    public AvisoService(AvisoRepository avisos, AnuncioRepository anuncios) {
        this.avisos = avisos;
        this.anuncios = anuncios;
    }

    /** Um aviso por conta, anúncio e radar. A segunda combinação igual não cria outra linha. */
    @Transactional
    public Aviso registrar(String whatsapp, AlertaBusca alerta, AlertaNotificador.NovoAnuncio dados) {
        if (whatsapp == null || whatsapp.isBlank() || alerta == null || alerta.getId() == null || dados == null) {
            return null;
        }
        Aviso jaExiste = avisos.findByWhatsappAndAnuncioIdAndAlertaId(whatsapp, dados.id(), alerta.getId())
                .orElse(null);
        if (jaExiste != null) {
            return jaExiste;
        }
        Anuncio anuncio = anuncios.findById(dados.id()).orElse(null);
        Aviso aviso = new Aviso();
        aviso.setWhatsapp(whatsapp);
        aviso.setAnuncioId(dados.id());
        aviso.setAlertaId(alerta.getId());
        aviso.setTitulo(titulo(anuncio, dados));
        aviso.setCidade(dados.cidade() == null ? "" : dados.cidade());
        aviso.setPreco(anuncio == null ? null : anuncio.getPreco());
        aviso.setFoto(anuncio == null ? null : anuncio.getUrlFotoPrincipal());
        aviso.setLido(false);
        aviso.setCriadaEm(LocalDateTime.now());
        try {
            return avisos.save(aviso);
        } catch (DataIntegrityViolationException ignorado) {
            // Outra combinação do mesmo lote e radar gravou a linha primeiro.
            return avisos.findByWhatsappAndAnuncioIdAndAlertaId(whatsapp, dados.id(), alerta.getId()).orElse(null);
        }
    }

    @Transactional(readOnly = true)
    public List<Aviso> listar(Usuario usuario) {
        return avisos.findTop50ByWhatsappOrderByCriadaEmDesc(whatsapp(usuario));
    }

    @Transactional(readOnly = true)
    public long naoLidos(Usuario usuario) {
        return avisos.countByWhatsappAndLidoFalse(whatsapp(usuario));
    }

    @Transactional
    public Aviso marcarLido(Usuario usuario, Long id) {
        Aviso aviso = avisos.findByIdAndWhatsapp(id, whatsapp(usuario))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aviso não encontrado."));
        if (!aviso.isLido()) {
            aviso.setLido(true);
            avisos.save(aviso);
        }
        return aviso;
    }

    private static String titulo(Anuncio anuncio, AlertaNotificador.NovoAnuncio dados) {
        if (anuncio != null && anuncio.getTitulo() != null && !anuncio.getTitulo().isBlank()) {
            String titulo = anuncio.getTitulo().trim();
            return titulo.length() > 180 ? titulo.substring(0, 180) : titulo;
        }
        if (dados.cidade() == null || dados.cidade().isBlank()) {
            return "Lote no Brasil";
        }
        return "Lote em " + dados.cidade();
    }

    private static String whatsapp(Usuario usuario) {
        if (usuario == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Entre de novo para ver os avisos.");
        }
        String numero = AuthService.normalizarWhatsapp(usuario.getWhatsapp());
        if (!PhoneUtils.celularBrasileiro(numero)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A conta não tem um celular válido.");
        }
        return numero;
    }
}
