package br.com.appcompregado.service;

import br.com.appcompregado.domain.AlertaBusca;
import br.com.appcompregado.domain.Aviso;
import br.com.appcompregado.repository.AlertaBuscaRepository;
import br.com.appcompregado.repository.DispositivoTokenRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Grava o aviso no app quando um anúncio casa com um radar. Não manda WhatsApp ao comprador. */
@Service
public class AlertaMatchService {

    private static final Logger log = LoggerFactory.getLogger(AlertaMatchService.class);
    private static final String NADA = "\u0000";

    private final AlertaBuscaRepository alertas;
    private final RadarNovidadeService novidades;
    private final AvisoService avisos;
    private final AvisoPushService push;
    private final DispositivoTokenRepository dispositivos;
    private final boolean habilitado;

    public AlertaMatchService(
            AlertaBuscaRepository alertas,
            RadarNovidadeService novidades,
            AvisoService avisos,
            AvisoPushService push,
            DispositivoTokenRepository dispositivos,
            @Value("${compregado.radar.enabled:true}") boolean habilitado) {
        this.alertas = alertas;
        this.novidades = novidades;
        this.avisos = avisos;
        this.push = push;
        this.dispositivos = dispositivos;
        this.habilitado = habilitado;
    }

    public void avisar(AlertaNotificador.NovoAnuncio anuncio) {
        if (!habilitado || anuncio == null) {
            return;
        }
        List<AlertaBusca> combinados = alertas.combinar(
                ouNada(anuncio.raca()), ouNada(anuncio.cidade()), ouNada(anuncio.categoria()));
        Set<String> contas = new HashSet<>();
        for (AlertaBusca alerta : combinados) {
            if (!AlertaBuscaService.combina(alerta.getCidade(), anuncio.cidade())) {
                continue;
            }
            if (PhoneUtils.mesmoNumero(alerta.getWhatsapp(), anuncio.telefoneVendedor())) {
                continue;
            }
            String destino = PhoneUtils.normalizar(alerta.getWhatsapp());
            // Sem aparelho registrado a conta não está no app. Logout apaga o token.
            if (dispositivos.findByWhatsapp(destino).isEmpty()) {
                log.info("Radar não avisou {}: conta sem sessão no aplicativo.", destino);
                continue;
            }
            try {
                Aviso aviso = avisos.registrar(destino, alerta, anuncio);
                push.notificar(destino, idDo(aviso, anuncio), aviso == null ? null : aviso.getId(), tituloDo(aviso), cidadeDo(aviso, anuncio));
            } catch (RuntimeException e) {
                log.warn("Radar não guardou o aviso de {}: {}", destino, e.getMessage());
            }
            if (!contas.add(destino)) {
                continue;
            }
            try {
                novidades.registrar(destino, anuncio);
            } catch (RuntimeException e) {
                log.warn("Radar não guardou a novidade de {}: {}", destino, e.getMessage());
            }
        }
    }

    private static long idDo(Aviso aviso, AlertaNotificador.NovoAnuncio anuncio) {
        if (aviso != null && aviso.getAnuncioId() != null) {
            return aviso.getAnuncioId();
        }
        return anuncio.id();
    }

    private static String tituloDo(Aviso aviso) {
        if (aviso != null && aviso.getTitulo() != null && !aviso.getTitulo().isBlank()) {
            return aviso.getTitulo();
        }
        return "gado";
    }

    private static String cidadeDo(Aviso aviso, AlertaNotificador.NovoAnuncio anuncio) {
        if (aviso != null && aviso.getCidade() != null && !aviso.getCidade().isBlank()) {
            return aviso.getCidade();
        }
        if (anuncio.cidade() == null || anuncio.cidade().isBlank()) {
            return "sua região";
        }
        return anuncio.cidade();
    }

    private static String ouNada(String valor) {
        return valor == null || valor.isBlank() ? NADA : valor;
    }
}
