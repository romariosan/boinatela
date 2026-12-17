package br.com.appcompregado.web;

import br.com.appcompregado.service.AnalyticsService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Rastreio público. Sempre 204: um campo ruim não quebra a navegação. */
@RestController
public class AnalyticsController {

    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @PostMapping("/api/analytics/track")
    public ResponseEntity<Void> track(HttpServletRequest request) {
        try {
            analytics.registrar(lerCorpo(request), request.getHeader(HttpHeaders.USER_AGENT));
        } catch (Exception ignored) {
            // O insert e o corpo opcional não podem estourar para quem está navegando.
        }
        return ResponseEntity.noContent().build();
    }

    private static byte[] lerCorpo(HttpServletRequest request) throws IOException {
        byte[] corpo = request.getInputStream().readNBytes(AnalyticsService.MAX_CORPO + 1);
        if (corpo.length > AnalyticsService.MAX_CORPO) {
            return new byte[0];
        }
        return corpo;
    }
}
