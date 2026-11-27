package br.com.appcompregado.service;

import br.com.appcompregado.domain.Anuncio;
import br.com.appcompregado.domain.RadarNovidade;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.repository.AnuncioRepository;
import br.com.appcompregado.repository.RadarNovidadeRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RadarNovidadeService {

    private final RadarNovidadeRepository novidades;
    private final AnuncioRepository anuncios;

    public RadarNovidadeService(RadarNovidadeRepository novidades, AnuncioRepository anuncios) {
        this.novidades = novidades;
        this.anuncios = anuncios;
    }

    /** Um lote por conta. A segunda combinação do mesmo anúncio não cria outra linha. */
    @Transactional
    public void registrar(String whatsapp, AlertaNotificador.NovoAnuncio dados) {
        if (whatsapp == null || whatsapp.isBlank() || dados == null) {
            return;
        }
        if (novidades.existsByWhatsappAndAnuncioId(whatsapp, dados.id())) {
            return;
        }
        Anuncio anuncio = anuncios.findById(dados.id()).orElse(null);
        RadarNovidade novidade = new RadarNovidade();
        novidade.setWhatsapp(whatsapp);
        novidade.setAnuncioId(dados.id());
        novidade.setTitulo(titulo(anuncio, dados));
        novidade.setCidade(dados.cidade() == null ? "" : dados.cidade());
        novidade.setPreco(anuncio == null ? null : anuncio.getPreco());
        novidade.setFoto(anuncio == null ? null : anuncio.getUrlFotoPrincipal());
        novidade.setVisto(false);
        novidade.setCriadaEm(LocalDateTime.now());
        try {
            novidades.save(novidade);
        } catch (DataIntegrityViolationException ignorado) {
            // Outra combinação do mesmo lote gravou a linha primeiro.
        }
    }

    @Transactional(readOnly = true)
    public List<RadarNovidade> listar(Usuario usuario) {
        return novidades.findTop30ByWhatsappOrderByCriadaEmDesc(whatsapp(usuario));
    }

    @Transactional
    public void marcarVistas(Usuario usuario) {
        novidades.marcarVistas(whatsapp(usuario));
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
        String numero = AuthService.normalizarWhatsapp(usuario.getWhatsapp());
        if (!PhoneUtils.celularBrasileiro(numero)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A conta não tem um celular válido.");
        }
        return numero;
    }
}
