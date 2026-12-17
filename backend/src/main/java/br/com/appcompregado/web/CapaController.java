package br.com.appcompregado.web;

import br.com.appcompregado.service.ArmazenamentoLocalService;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Miniatura da vitrine. O arquivo original continua em /uploads/{nome}. */
@RestController
public class CapaController {

    private final ArmazenamentoLocalService armazenamento;

    public CapaController(ArmazenamentoLocalService armazenamento) {
        this.armazenamento = armazenamento;
    }

    @GetMapping("/uploads/capa/{nome:.+}")
    public ResponseEntity<byte[]> capa(@PathVariable String nome) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .body(armazenamento.bytesCapa(nome));
    }
}
