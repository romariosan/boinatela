package br.com.appcompregado.web;

import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.service.AlertaBuscaService;
import br.com.appcompregado.service.RadarNovidadeService;
import br.com.appcompregado.web.dto.AlertaBuscaRequest;
import br.com.appcompregado.web.dto.AlertaBuscaResponse;
import br.com.appcompregado.web.dto.AtivoAlertaRequest;
import br.com.appcompregado.web.dto.RadarNovidadeResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/alertas")
public class AlertaController {

    private final AlertaBuscaService alertas;
    private final RadarNovidadeService novidades;

    public AlertaController(AlertaBuscaService alertas, RadarNovidadeService novidades) {
        this.alertas = alertas;
        this.novidades = novidades;
    }

    @GetMapping
    public List<AlertaBuscaResponse> listar(@AuthenticationPrincipal Usuario usuario) {
        return alertas.listar(usuario).stream().map(AlertaBuscaResponse::from).toList();
    }

    @PostMapping
    public AlertaBuscaResponse criar(
            @AuthenticationPrincipal Usuario usuario, @Valid @RequestBody AlertaBuscaRequest request) {
        return AlertaBuscaResponse.from(alertas.criar(usuario, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        alertas.excluir(usuario, id);
    }

    @PatchMapping("/{id}")
    public AlertaBuscaResponse ativo(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id,
            @Valid @RequestBody AtivoAlertaRequest request) {
        return AlertaBuscaResponse.from(alertas.definirAtivo(usuario, id, request.ativo()));
    }

    @GetMapping("/novidades")
    public List<RadarNovidadeResponse> novidades(@AuthenticationPrincipal Usuario usuario) {
        return novidades.listar(usuario).stream().map(RadarNovidadeResponse::from).toList();
    }

    @PostMapping("/novidades/vistas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marcarVistas(@AuthenticationPrincipal Usuario usuario) {
        novidades.marcarVistas(usuario);
    }
}
