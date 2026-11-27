package br.com.appcompregado.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.appcompregado.domain.AlertaBusca;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.repository.AlertaBuscaRepository;
import br.com.appcompregado.web.dto.AlertaBuscaRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AlertaBuscaServiceTest {

    @Mock
    private AlertaBuscaRepository alertas;

    @Test
    void semContaPedeParaEntrarDeNovo() {
        AlertaBuscaService service = new AlertaBuscaService(alertas);

        ResponseStatusException erro = assertThrows(
                ResponseStatusException.class,
                () -> service.criar(null, new AlertaBuscaRequest("", "", "Planaltina - GO")));

        assertEquals(HttpStatus.UNAUTHORIZED, erro.getStatusCode());
        verify(alertas, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void sextoRadarPedeParaExcluirUm() {
        when(alertas.findByWhatsappAndRacaAndCategoriaPilarAndCidade("61998411786", "", "", "Planaltina - GO"))
                .thenReturn(Optional.empty());
        when(alertas.countByWhatsapp("61998411786")).thenReturn(5L);
        AlertaBuscaService service = new AlertaBuscaService(alertas);

        ResponseStatusException erro = assertThrows(
                ResponseStatusException.class,
                () -> service.criar(conta(), new AlertaBuscaRequest("", "", "Planaltina - GO")));

        assertEquals(AlertaBuscaService.LIMITE_MENSAGEM, erro.getReason());
        verify(alertas, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void oMesmoRadarNaoContaComoOutro() {
        AlertaBusca existente = new AlertaBusca();
        existente.setWhatsapp("61998411786");
        existente.setCidade("Planaltina - GO");
        existente.setAtivo(true);
        when(alertas.findByWhatsappAndRacaAndCategoriaPilarAndCidade("61998411786", "", "", "Planaltina - GO"))
                .thenReturn(Optional.of(existente));
        AlertaBuscaService service = new AlertaBuscaService(alertas);

        AlertaBusca salvo = service.criar(conta(), new AlertaBuscaRequest("", "", "Planaltina - GO"));

        assertEquals(existente, salvo);
        verify(alertas, never()).countByWhatsapp("61998411786");
    }

    private static Usuario conta() {
        Usuario usuario = new Usuario();
        usuario.setWhatsapp("61998411786");
        return usuario;
    }
}
