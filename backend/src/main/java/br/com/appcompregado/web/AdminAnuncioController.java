package br.com.appcompregado.web;

import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.service.AdminAnuncioService;
import br.com.appcompregado.web.dto.AdminAnuncioCriarRequest;
import br.com.appcompregado.web.dto.AdminAnuncioEditarRequest;
import br.com.appcompregado.web.dto.AdminAnuncioResponse;
import br.com.appcompregado.web.dto.StatusContatoRequest;
import br.com.appcompregado.web.dto.StatusPublicacaoRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/anuncios")
public class AdminAnuncioController {

    private final AdminAnuncioService admin;
    private final ObjectMapper objectMapper;

    public AdminAnuncioController(AdminAnuncioService admin, ObjectMapper objectMapper) {
        this.admin = admin;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public List<AdminAnuncioResponse> todos(@AuthenticationPrincipal Usuario usuario) {
        return admin.listarTodos(usuario);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AdminAnuncioResponse criar(
            @AuthenticationPrincipal Usuario usuario, @RequestBody AdminAnuncioCriarRequest body) {
        return admin.criar(usuario, body);
    }

    /** Mesmo formato da publicação do app: parte {@code dados} (JSON) e parte {@code imagens}. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AdminAnuncioResponse criarComFoto(
            @AuthenticationPrincipal Usuario usuario,
            @RequestPart("dados") String dadosJson,
            @RequestPart(value = "imagens", required = false) List<MultipartFile> imagens) {
        return admin.criar(usuario, lerDados(dadosJson), imagens);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@AuthenticationPrincipal Usuario usuario, @PathVariable Long id) {
        admin.excluir(usuario, id);
    }

    @GetMapping("/pendentes")
    public List<AdminAnuncioResponse> pendentes(@AuthenticationPrincipal Usuario usuario) {
        return admin.pendentesModeracao(usuario);
    }

    @GetMapping("/prospeccao")
    public List<AdminAnuncioResponse> prospeccao(@AuthenticationPrincipal Usuario usuario) {
        return admin.pendentesContato(usuario);
    }

    @PatchMapping("/{id}/publicacao")
    public AdminAnuncioResponse publicacao(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id,
            @Valid @RequestBody StatusPublicacaoRequest body) {
        return admin.alterarPublicacao(usuario, id, body.status());
    }

    @PatchMapping("/{id}/contato")
    public AdminAnuncioResponse contato(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id,
            @Valid @RequestBody StatusContatoRequest body) {
        return admin.alterarContato(usuario, id, body.status());
    }

    @PatchMapping("/{id}")
    public AdminAnuncioResponse editar(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id,
            @RequestBody AdminAnuncioEditarRequest body) {
        return admin.editar(usuario, id, body);
    }

    private AdminAnuncioCriarRequest lerDados(String dadosJson) {
        try {
            AdminAnuncioCriarRequest body = objectMapper.readValue(dadosJson, AdminAnuncioCriarRequest.class);
            if (body == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dados do anúncio inválidos.");
            }
            return body;
        } catch (JsonProcessingException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dados do anúncio inválidos.");
        }
    }
}
