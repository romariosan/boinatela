package br.com.appcompregado.service;

import br.com.appcompregado.domain.DispositivoToken;
import br.com.appcompregado.repository.DispositivoTokenRepository;
import br.com.appcompregado.service.FcmCliente.FcmAviso;
import br.com.appcompregado.service.FcmCliente.FcmResultado;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manda o aviso do radar ao celular do comprador. Sem credencial, o sino e a vigia local seguem. */
@Service
public class AvisoPushService {

    private static final Logger log = LoggerFactory.getLogger(AvisoPushService.class);

    private final DispositivoTokenRepository dispositivos;
    private final FcmCliente fcm;
    private final AtomicBoolean avisouSemCredencial = new AtomicBoolean();

    public AvisoPushService(DispositivoTokenRepository dispositivos, FcmCliente fcm) {
        this.dispositivos = dispositivos;
        this.fcm = fcm;
    }

    @Transactional
    public void notificar(String whatsapp, long anuncioId, Long avisoId, String titulo, String cidade) {
        try {
            enviar(whatsapp, anuncioId, avisoId, titulo, cidade);
        } catch (RuntimeException e) {
            log.warn("Push do radar não saiu para o anúncio {}.", anuncioId);
        }
    }

    private void enviar(String whatsapp, long anuncioId, Long avisoId, String titulo, String cidade) {
        String conta = PhoneUtils.normalizar(whatsapp);
        if (conta.isBlank() || anuncioId <= 0) {
            return;
        }
        if (!fcm.disponivel()) {
            if (avisouSemCredencial.compareAndSet(false, true)) {
                log.info("Push do radar sem credencial Firebase. O aviso fica no sino.");
            }
            return;
        }
        String nome = limpo(titulo, "gado");
        String lugar = limpo(cidade, "sua região");
        FcmAviso aviso = new FcmAviso(
                "Chegou um lote de " + nome + " em " + lugar,
                nome + " · " + lugar,
                anuncioId,
                avisoId);
        for (DispositivoToken aparelho : dispositivos.findByWhatsapp(conta)) {
            String token = aparelho.getToken();
            if (!tokenDePush(token, aparelho.getPlataforma())) {
                continue;
            }
            FcmResultado resultado = fcm.enviar(token, aviso);
            if (resultado == FcmResultado.NAO_REGISTRADO) {
                try {
                    dispositivos.delete(aparelho);
                } catch (RuntimeException e) {
                    log.warn("Não apaguei o token vencido do anúncio {}.", anuncioId);
                }
            }
        }
    }

    static boolean tokenDePush(String token, String plataforma) {
        if (token == null || token.isBlank() || token.startsWith("cg-")) {
            return false;
        }
        if (plataforma == null || plataforma.isBlank()) {
            return true;
        }
        String valor = plataforma.trim();
        return "android".equalsIgnoreCase(valor) || "ios".equalsIgnoreCase(valor);
    }

    private static String limpo(String valor, String padrao) {
        if (valor == null || valor.isBlank()) {
            return padrao;
        }
        String texto = valor.trim().replaceAll("\\s+", " ");
        return texto.length() > 160 ? texto.substring(0, 160) : texto;
    }
}
