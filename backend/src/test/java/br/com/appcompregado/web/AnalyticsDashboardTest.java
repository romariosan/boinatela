package br.com.appcompregado.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.appcompregado.domain.SiteAccessLog;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.domain.enums.TipoDispositivo;
import br.com.appcompregado.repository.SiteAccessLogRepository;
import br.com.appcompregado.repository.UsuarioRepository;
import br.com.appcompregado.security.JwtService;
import br.com.appcompregado.service.AnalyticsService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnalyticsDashboardTest {

    private static final String V1 = "11111111-1111-4111-8111-111111111111";
    private static final String V2 = "22222222-2222-4222-8222-222222222222";
    private static final String V3 = "33333333-3333-4333-8333-333333333333";
    private static final String V4 = "44444444-4444-4444-8444-444444444444";
    private static final String ROBO = "55555555-5555-4555-8555-555555555555";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SiteAccessLogRepository acessos;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private JwtService jwt;

    @Autowired
    private ObjectMapper json;

    @AfterEach
    void limpar() {
        acessos.deleteAll();
        for (String whatsapp : new String[] {"61977110001", "61977110002"}) {
            usuarios.findByWhatsapp(whatsapp).ifPresent(usuarios::delete);
        }
    }

    @Test
    void agregaVisitantesUnicosENaoGravaRanger() throws Exception {
        LocalDateTime agora = LocalDateTime.now(AnalyticsService.ZONA);
        gravar(V3, "/tabs/tab3", "banner", TipoDispositivo.DESKTOP, agora.minusDays(3));
        gravar(V4, "/anuncio/20", "whatsapp", TipoDispositivo.MOBILE, agora.minusDays(20));

        track(V1, "/tabs/tab1", "whatsapp", "MOBILE", "Mozilla/5.0").andExpect(status().isNoContent());
        track(V1, "/anuncio/10", "whatsapp", "MOBILE", "Mozilla/5.0").andExpect(status().isNoContent());
        track(V2, "/tabs/tab1", "banner", "DESKTOP", "Mozilla/5.0").andExpect(status().isNoContent());
        track(V1, "/ranger", null, "DESKTOP", "Mozilla/5.0").andExpect(status().isNoContent());
        track(V1, "/ranger/painel", "direto", "MOBILE", "Mozilla/5.0").andExpect(status().isNoContent());
        track(ROBO, "/tabs/tab1", "banner", "DESKTOP", "Mozilla/5.0 (compatible; Googlebot/2.1)")
                .andExpect(status().isNoContent());
        track(V1, "/" + "x".repeat(500), "banner", "DESKTOP", "Mozilla/5.0").andExpect(status().isNoContent());
        mvc.perform(post("/api/analytics/track")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isNoContent());

        assertThat(acessos.findAll())
                .allSatisfy(item -> assertThat(item.getPath().toLowerCase()).doesNotContain("/ranger"));
        assertThat(acessos.count()).isEqualTo(5);

        int semLogin = mvc.perform(get("/api/admin/analytics/dashboard").param("period", "DAILY"))
                .andReturn()
                .getResponse()
                .getStatus();
        assertThat(semLogin).isIn(401, 403);

        Usuario comum = usuario("61977110002", false);
        mvc.perform(get("/api/admin/analytics/dashboard")
                        .param("period", "DAILY")
                        .header(HttpHeaders.AUTHORIZATION, bearer(comum)))
                .andExpect(status().isBadRequest());

        Usuario admin = usuario("61977110001", true);
        JsonNode diario = painel(admin, "DAILY");
        assertThat(diario.get("totalPageviews").asLong()).isEqualTo(3);
        assertThat(diario.get("uniqueVisitors").asLong()).isEqualTo(2);
        assertThat(diario.get("uniqueVisitors").asLong()).isLessThan(diario.get("totalPageviews").asLong());
        assertThat(diario.get("timeSeries")).hasSize(24);
        assertThat(soma(diario.get("timeSeries"))).isEqualTo(3);
        assertThat(contagem(diario.get("topPages"), "/tabs/tab1")).isEqualTo(2);
        assertThat(rotulos(diario.get("topPages"))).noneMatch(path -> path.contains("/ranger"));
        assertThat(contagem(diario.get("topSources"), "whatsapp")).isEqualTo(2);
        assertThat(contagem(diario.get("topSources"), "banner")).isEqualTo(1);
        assertThat(diario.get("deviceBreakdown").get("mobile").asLong()).isEqualTo(2);
        assertThat(diario.get("deviceBreakdown").get("desktop").asLong()).isEqualTo(1);

        JsonNode semanal = painel(admin, "WEEKLY");
        assertThat(semanal.get("totalPageviews").asLong()).isEqualTo(4);
        assertThat(semanal.get("uniqueVisitors").asLong()).isEqualTo(3);
        assertThat(semanal.get("timeSeries")).hasSize(7);

        JsonNode mensal = painel(admin, "MONTHLY");
        assertThat(mensal.get("totalPageviews").asLong()).isEqualTo(5);
        assertThat(mensal.get("uniqueVisitors").asLong()).isEqualTo(4);
        assertThat(mensal.get("timeSeries")).hasSize(30);
    }

    private JsonNode painel(Usuario admin, String period) throws Exception {
        String corpo = mvc.perform(get("/api/admin/analytics/dashboard")
                        .param("period", period)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(corpo);
    }

    private org.springframework.test.web.servlet.ResultActions track(
            String visitor, String path, String source, String device, String userAgent) throws Exception {
        String sourceJson = source == null ? "null" : "\"" + source + "\"";
        String corpo = """
                {"visitorId":"%s","path":"%s","source":%s,"deviceType":"%s","referrer":"https://example.test"}
                """.formatted(visitor, path, sourceJson, device);
        return mvc.perform(post("/api/analytics/track")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.USER_AGENT, userAgent)
                .content(corpo));
    }

    private void gravar(String visitor, String path, String source, TipoDispositivo device, LocalDateTime quando) {
        SiteAccessLog item = new SiteAccessLog();
        item.setVisitorId(visitor);
        item.setPath(path);
        item.setSource(source);
        item.setDeviceType(device);
        item.setCreatedAt(quando);
        acessos.save(item);
    }

    private static long soma(JsonNode serie) {
        long total = 0;
        for (JsonNode ponto : serie) {
            total += ponto.get("pageviews").asLong();
        }
        return total;
    }

    private static long contagem(JsonNode lista, String label) {
        for (JsonNode item : lista) {
            if (label.equals(item.get("label").asText())) {
                return item.get("count").asLong();
            }
        }
        return 0;
    }

    private static java.util.List<String> rotulos(JsonNode lista) {
        java.util.List<String> rotulos = new java.util.ArrayList<>();
        for (JsonNode item : lista) {
            rotulos.add(item.get("label").asText());
        }
        return rotulos;
    }

    private String bearer(Usuario usuario) {
        return "Bearer " + jwt.gerarToken(usuario);
    }

    private Usuario usuario(String whatsapp, boolean admin) {
        Usuario usuario = usuarios.findByWhatsapp(whatsapp).orElseGet(Usuario::new);
        usuario.setNome("Analytics " + whatsapp);
        usuario.setWhatsapp(whatsapp);
        usuario.setSenha("x");
        usuario.setAdmin(admin);
        usuario.setTelefoneVerificado(true);
        return usuarios.save(usuario);
    }
}
