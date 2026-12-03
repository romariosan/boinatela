package br.com.appcompregado.web;

import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.service.AvisoService;
import br.com.appcompregado.service.DispositivoTokenService;
import br.com.appcompregado.web.dto.AvisoResponse;
import br.com.appcompregado.web.dto.ContagemAvisoResponse;
import br.com.appcompregado.web.dto.DispositivoTokenRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AvisoController {

    private final AvisoService avisos;
    private final DispositivoTokenService dispositivos;

    public AvisoController(AvisoService avisos, DispositivoTokenService dispositivos) {
        this.avisos = avisos;
        this.dispositivos = dispositivos;
    }

    @GetMapping("/api/avisos")
    public List<AvisoResponse> listar(@AuthenticationPrincipal Usuario usuario) {
        return avisos.listar(usuario).stream().map(AvisoResponse::from).toList();
    }

    @GetMapping("/api/avisos/nao-lidos")
    public ContagemAvisoResponse naoLidos(@AuthenticationPrincipal Usuario usuario) {
        return new ContagemAvisoResponse(avisos.naoLidos(usuario));
    }

    @PostMapping("/api/avisos/{id}/lido")
    public AvisoResponse marcarLido(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        return AvisoResponse.from(avisos.marcarLido(usuario, id));
    }

    @PostMapping("/api/dispositivos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registrarDispositivo(
            @AuthenticationPrincipal Usuario usuario, @Valid @RequestBody DispositivoTokenRequest request) {
        dispositivos.registrar(usuario, request.token(), request.plataforma());
    }

    @DeleteMapping("/api/dispositivos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removerDispositivo(
            @AuthenticationPrincipal Usuario usuario, @Valid @RequestBody DispositivoTokenRequest request) {
        dispositivos.remover(usuario, request.token());
    }
}
