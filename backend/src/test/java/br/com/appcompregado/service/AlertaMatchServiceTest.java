package br.com.appcompregado.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.appcompregado.domain.AlertaBusca;
import br.com.appcompregado.domain.Aviso;
import br.com.appcompregado.domain.DispositivoToken;
import br.com.appcompregado.repository.AlertaBuscaRepository;
import br.com.appcompregado.repository.DispositivoTokenRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AlertaMatchServiceTest {

    @Mock
    private AlertaBuscaRepository alertas;

    @Mock
    private RadarNovidadeService novidades;

    @Mock
    private AvisoService avisos;

    @Mock
    private AvisoPushService push;

    @Test
    void cadaRadarDaMesmaContaGeraUmAvisoENaoMandaWhatsapp() {
        when(alertas.combinar(anyString(), anyString(), anyString())).thenReturn(List.of(
                alerta(1L, "61998411786", "NELORE", ""),
                alerta(2L, "5561998411786", "", "GO")));
        when(avisos.registrar(anyString(), any(AlertaBusca.class), any()))
                .thenReturn(avisoGravado(15L, 9L, "Nelore mocho", "Formosa - GO"));
        AlertaMatchService service = new AlertaMatchService(alertas, novidades, avisos, push, true);

        service.avisar(new AlertaNotificador.NovoAnuncio(
                9L, "NELORE", "Formosa - GO", "BEZERRO", 20, "https://appcompregado.com.br/lote/9", "61888887777"));

        verify(avisos, times(2)).registrar(eq("61998411786"), any(AlertaBusca.class), any());
        verify(novidades, times(1)).registrar(eq("61998411786"), any());
        verify(push, times(2)).notificar(eq("61998411786"), eq(9L), eq(15L), eq("Nelore mocho"), eq("Formosa - GO"));
        verify(push, never()).notificar(eq("61888887777"), anyLong(), nullable(Long.class), any(), any());
    }

    @Test
    void naoAvisaOVendedorDoProprioAnuncio() {
        when(alertas.combinar(anyString(), anyString(), anyString()))
                .thenReturn(List.of(alerta(3L, "61998411786", "NELORE", "")));
        AlertaMatchService service = new AlertaMatchService(alertas, novidades, avisos, push, true);

        service.avisar(new AlertaNotificador.NovoAnuncio(
                9L, "NELORE", "Formosa - GO", "BEZERRO", 20, "https://appcompregado.com.br/lote/9", "61998411786"));

        verify(avisos, never()).registrar(anyString(), any(), any());
        verify(novidades, never()).registrar(anyString(), any());
        verify(push, never()).notificar(anyString(), anyLong(), nullable(Long.class), any(), any());
    }

    @Test
    void semCredencialFirebaseOMatchAindaGravaOAvisoDoComprador() {
        when(alertas.combinar(anyString(), anyString(), anyString()))
                .thenReturn(List.of(alerta(4L, "61998411786", "NELORE", "")));
        DispositivoTokenRepository dispositivos = org.mockito.Mockito.mock(DispositivoTokenRepository.class);
        AvisoPushService pushReal = new AvisoPushService(dispositivos, new FcmHttpCliente(""));
        AlertaMatchService service = new AlertaMatchService(alertas, novidades, avisos, pushReal, true);

        service.avisar(new AlertaNotificador.NovoAnuncio(
                9L, "NELORE", "Formosa - GO", "BEZERRO", 20, "https://appcompregado.com.br/lote/9", "61888887777"));

        verify(avisos).registrar(eq("61998411786"), any(AlertaBusca.class), any());
        verify(novidades).registrar(eq("61998411786"), any());
        verify(dispositivos, never()).findByWhatsapp(anyString());
        verify(dispositivos, never()).delete(any(DispositivoToken.class));
    }

    private static AlertaBusca alerta(Long id, String whatsapp, String raca, String cidade) {
        AlertaBusca alerta = new AlertaBusca();
        alerta.setWhatsapp(whatsapp);
        alerta.setRaca(raca);
        alerta.setCidade(cidade);
        alerta.setCategoriaPilar("");
        alerta.setAtivo(true);
        try {
            var campo = AlertaBusca.class.getDeclaredField("id");
            campo.setAccessible(true);
            campo.set(alerta, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return alerta;
    }

    private static Aviso avisoGravado(Long id, Long anuncioId, String titulo, String cidade) {
        Aviso aviso = new Aviso();
        aviso.setAnuncioId(anuncioId);
        aviso.setTitulo(titulo);
        aviso.setCidade(cidade);
        try {
            var campo = Aviso.class.getDeclaredField("id");
            campo.setAccessible(true);
            campo.set(aviso, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return aviso;
    }
}
