package br.com.appcompregado.web;

import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.service.AnalyticsService;
import br.com.appcompregado.service.PeriodoAnalytics;
import br.com.appcompregado.web.dto.AnalyticsDashboardResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/analytics")
public class AdminAnalyticsController {

    private final AnalyticsService analytics;

    public AdminAnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/dashboard")
    public AnalyticsDashboardResponse dashboard(
            @AuthenticationPrincipal Usuario usuario,
            @RequestParam(name = "period", defaultValue = "DAILY") String period) {
        return analytics.painel(usuario, PeriodoAnalytics.interpretar(period));
    }
}
