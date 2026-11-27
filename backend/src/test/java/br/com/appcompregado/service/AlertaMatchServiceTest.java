package br.com.appcompregado.service;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.appcompregado.domain.AlertaBusca;
import br.com.appcompregado.repository.AlertaBuscaRepository;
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
    private WhatsAppSystemService chip;

    @Mock
    private RadarNovidadeService novidades;

    @Test
    void variosRadaresDoMesmoNumeroGeramUmAviso() {
        when(alertas.combinar(anyString(), anyString(), anyString())).thenReturn(List.of(
                alerta("61998411786", "NELORE", ""),
                alerta("5561998411786", "", "GO")));
        AlertaMatchService service = new AlertaMatchService(alertas, chip, novidades, true);

        service.avisar(new AlertaNotificador.NovoAnuncio(
                9L, "NELORE", "Formosa - GO", "BEZERRO", 20, "https://appcompregado.com.br/lote/9", "61888887777"));

        verify(chip, times(1)).enviar(eq("61998411786"), anyString());
    }

    @Test
    void naoAvisaOVendedorDoProprioAnuncio() {
        when(alertas.combinar(anyString(), anyString(), anyString()))
                .thenReturn(List.of(alerta("61998411786", "NELORE", "")));
        AlertaMatchService service = new AlertaMatchService(alertas, chip, novidades, true);

        service.avisar(new AlertaNotificador.NovoAnuncio(
                9L, "NELORE", "Formosa - GO", "BEZERRO", 20, "https://appcompregado.com.br/lote/9", "61998411786"));

        verify(chip, never()).enviar(anyString(), anyString());
    }

    private static AlertaBusca alerta(String whatsapp, String raca, String cidade) {
        AlertaBusca alerta = new AlertaBusca();
        alerta.setWhatsapp(whatsapp);
        alerta.setRaca(raca);
        alerta.setCidade(cidade);
        alerta.setCategoriaPilar("");
        alerta.setAtivo(true);
        return alerta;
    }
}
