package br.com.appcompregado.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.appcompregado.domain.DispositivoToken;
import br.com.appcompregado.repository.DispositivoTokenRepository;
import br.com.appcompregado.service.FcmCliente.FcmAviso;
import br.com.appcompregado.service.FcmCliente.FcmResultado;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AvisoPushServiceTest {

    @Mock
    private DispositivoTokenRepository dispositivos;

    @Test
    void mandaSoOTituloDoLoteParaOTokenDoComprador() {
        DispositivoToken celular = aparelho("fcm-token-do-comprador-1234", "android");
        DispositivoToken local = aparelho("cg-token-local-da-vigia", "android");
        DispositivoToken navegador = aparelho("token-do-navegador-web-1234", "web");
        when(dispositivos.findByWhatsapp("61998411786")).thenReturn(List.of(celular, local, navegador));
        AtomicInteger envios = new AtomicInteger();
        FcmAviso[] capturado = new FcmAviso[1];
        AvisoPushService service = new AvisoPushService(dispositivos, new FcmCliente() {
            @Override
            public boolean disponivel() {
                return true;
            }

            @Override
            public FcmResultado enviar(String token, FcmAviso aviso) {
                envios.incrementAndGet();
                capturado[0] = aviso;
                assertEquals("fcm-token-do-comprador-1234", token);
                return FcmResultado.ENVIADO;
            }
        });

        service.notificar("61998411786", 9L, 15L, "Nelore mocho", "Formosa - GO");

        assertEquals(1, envios.get());
        assertEquals("Chegou um lote de Nelore mocho em Formosa - GO", capturado[0].titulo());
        assertEquals("Nelore mocho · Formosa - GO", capturado[0].corpo());
        assertEquals(9L, capturado[0].anuncioId());
        assertEquals(15L, capturado[0].avisoId());
        verify(dispositivos, never()).delete(any());
    }

    @Test
    void apagaTokenQueOFCMMarcaComoNaoRegistrado() {
        DispositivoToken celular = aparelho("fcm-token-vencido-12345678", "android");
        when(dispositivos.findByWhatsapp("61998411786")).thenReturn(List.of(celular));
        AvisoPushService service = new AvisoPushService(dispositivos, new FcmCliente() {
            @Override
            public boolean disponivel() {
                return true;
            }

            @Override
            public FcmResultado enviar(String token, FcmAviso aviso) {
                return FcmResultado.NAO_REGISTRADO;
            }
        });

        service.notificar("61998411786", 9L, 15L, "Nelore mocho", "Formosa - GO");

        verify(dispositivos).delete(celular);
    }

    @Test
    void semCredencialNaoChamaARedeNemApagaToken() {
        AvisoPushService service = new AvisoPushService(dispositivos, new FcmHttpCliente(""));

        assertDoesNotThrow(() -> service.notificar("61998411786", 9L, 15L, "Nelore mocho", "Formosa - GO"));

        verify(dispositivos, never()).findByWhatsapp(anyString());
        verify(dispositivos, never()).delete(any());
    }

    @Test
    void payloadLevaOAnuncioENaoTrataErroDeMensagemComoTokenMorto() {
        String json = FcmHttpCliente.corpo(
                "fcm-token-do-comprador-1234",
                new FcmAviso("Chegou um lote de Nelore mocho em Formosa - GO", "Nelore mocho · Formosa - GO", 9L, 15L));

        assertTrue(json.contains("\"anuncioId\":\"9\""));
        assertTrue(json.contains("\"avisoId\":\"15\""));
        assertTrue(json.contains("Chegou um lote de Nelore mocho em Formosa - GO"));
        assertFalse(json.contains("private_key"));
        assertEquals(FcmResultado.ENVIADO, FcmHttpCliente.classificar(200, "{}"));
        assertEquals(
                FcmResultado.NAO_REGISTRADO,
                FcmHttpCliente.classificar(404, "{\"error\":{\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}"));
        assertEquals(
                FcmResultado.FALHOU,
                FcmHttpCliente.classificar(400, "{\"error\":{\"details\":[{\"errorCode\":\"INVALID_ARGUMENT\"}]}}"));
    }

    private static DispositivoToken aparelho(String token, String plataforma) {
        DispositivoToken aparelho = new DispositivoToken();
        aparelho.setWhatsapp("61998411786");
        aparelho.setToken(token);
        aparelho.setPlataforma(plataforma);
        return aparelho;
    }
}
