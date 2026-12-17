package br.com.appcompregado.service;

import br.com.appcompregado.domain.SiteAccessLog;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.domain.enums.TipoDispositivo;
import br.com.appcompregado.repository.SiteAccessLogRepository;
import br.com.appcompregado.web.dto.AnalyticsDashboardResponse;
import br.com.appcompregado.web.dto.AnalyticsDashboardResponse.ContagemItem;
import br.com.appcompregado.web.dto.AnalyticsDashboardResponse.DeviceBreakdown;
import br.com.appcompregado.web.dto.AnalyticsDashboardResponse.PontoSerie;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AnalyticsService {

    public static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    public static final int MAX_CORPO = 8192;
    static final int MAX_PATH = 500;
    static final int MAX_ORIGEM = 80;
    static final int MAX_REFERRER = 500;

    private static final Logger log = LoggerFactory.getLogger(AnalyticsService.class);
    private static final Pattern UUID_V4 = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$");
    private static final Pattern ROBOS = Pattern.compile(
            "bot|crawler|spider|slurp|wget|curl|python-requests|headless|scrapy|semrush|ahrefs|petalbot|bytespider|facebookexternalhit",
            Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM");
    private static final int TOP = 10;

    private final SiteAccessLogRepository acessos;
    private final ObjectMapper json;

    public AnalyticsService(SiteAccessLogRepository acessos, ObjectMapper json) {
        this.acessos = acessos;
        this.json = json;
    }

    /**
     * Grava uma tela. Corpo inválido, robô, rota /ranger ou falha no banco não sobem para o cliente.
     */
    public void registrar(byte[] corpo, String userAgent) {
        try {
            if (robo(userAgent) || corpo == null || corpo.length == 0 || corpo.length > MAX_CORPO) {
                return;
            }
            JsonNode node = json.readTree(corpo);
            if (node == null || !node.isObject()) {
                return;
            }
            String path = caminho(texto(node, "path"));
            if (path == null) {
                return;
            }
            String visitorId = visitante(texto(node, "visitorId"));
            if (visitorId == null) {
                return;
            }
            SiteAccessLog item = new SiteAccessLog();
            item.setVisitorId(visitorId);
            item.setPath(path);
            item.setSource(origem(texto(node, "source"), texto(node, "origem")));
            item.setReferrer(cortar(texto(node, "referrer"), MAX_REFERRER));
            item.setDeviceType(dispositivo(texto(node, "deviceType")));
            item.setCreatedAt(LocalDateTime.now(ZONA));
            acessos.save(item);
        } catch (com.fasterxml.jackson.core.JacksonException ex) {
            log.debug("Rastreio ignorado: corpo inválido");
        } catch (Exception ex) {
            log.warn("Rastreio de acesso não gravado: {}", ex.getClass().getSimpleName());
        }
    }

    @Transactional(readOnly = true)
    public AnalyticsDashboardResponse painel(Usuario usuario, PeriodoAnalytics periodo) {
        exigirAdmin(usuario);
        PeriodoAnalytics janela = periodo == null ? PeriodoAnalytics.DAILY : periodo;
        LocalDate hoje = LocalDate.now(ZONA);
        LocalDateTime fim = hoje.plusDays(1).atStartOfDay();
        LocalDate inicioDia = switch (janela) {
            case DAILY -> hoje;
            case WEEKLY -> hoje.minusDays(6);
            case MONTHLY -> hoje.minusDays(29);
        };
        LocalDateTime inicio = inicioDia.atStartOfDay();

        long visualizacoes = acessos.countVisualizacoes(inicio, fim);
        long visitantes = acessos.countVisitantes(inicio, fim);
        return new AnalyticsDashboardResponse(
                visualizacoes,
                visitantes,
                serie(janela, inicioDia, inicio, fim),
                contagens(acessos.paginas(inicio, fim), false),
                contagens(acessos.origens(inicio, fim), true),
                aparelhos(acessos.dispositivos(inicio, fim)));
    }

    private List<PontoSerie> serie(
            PeriodoAnalytics periodo, LocalDate inicioDia, LocalDateTime inicio, LocalDateTime fim) {
        int faixas = periodo == PeriodoAnalytics.DAILY ? 24 : (periodo == PeriodoAnalytics.WEEKLY ? 7 : 30);
        long[] views = new long[faixas];
        List<Set<String>> pessoas = new ArrayList<>();
        for (int i = 0; i < faixas; i++) {
            pessoas.add(new HashSet<>());
        }
        for (Object[] linha : acessos.instantes(inicio, fim)) {
            LocalDateTime quando = instante(linha[0]);
            if (quando == null || linha[1] == null) {
                continue;
            }
            int indice = periodo == PeriodoAnalytics.DAILY
                    ? quando.getHour()
                    : (int) ChronoUnit.DAYS.between(inicioDia, quando.toLocalDate());
            if (indice < 0 || indice >= faixas) {
                continue;
            }
            views[indice]++;
            pessoas.get(indice).add(String.valueOf(linha[1]));
        }
        List<PontoSerie> pontos = new ArrayList<>(faixas);
        for (int i = 0; i < faixas; i++) {
            String label = periodo == PeriodoAnalytics.DAILY
                    ? String.format("%02dh", i)
                    : inicioDia.plusDays(i).format(DIA);
            pontos.add(new PontoSerie(label, views[i], pessoas.get(i).size()));
        }
        return pontos;
    }

    private static List<ContagemItem> contagens(List<Object[]> linhas, boolean origem) {
        Map<String, Long> mapa = new LinkedHashMap<>();
        for (Object[] linha : linhas) {
            String rotulo = linha[0] == null ? "" : String.valueOf(linha[0]).trim();
            if (origem && rotulo.isEmpty()) {
                rotulo = "direto";
            }
            if (rotulo.isEmpty()) {
                continue;
            }
            mapa.merge(rotulo, numero(linha[1]), Long::sum);
        }
        return mapa.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(TOP)
                .map(item -> new ContagemItem(item.getKey(), item.getValue()))
                .toList();
    }

    private static DeviceBreakdown aparelhos(List<Object[]> linhas) {
        long mobile = 0;
        long desktop = 0;
        for (Object[] linha : linhas) {
            long quantidade = numero(linha[1]);
            if (linha[0] == TipoDispositivo.MOBILE || "MOBILE".equals(String.valueOf(linha[0]))) {
                mobile += quantidade;
            } else {
                desktop += quantidade;
            }
        }
        return new DeviceBreakdown(mobile, desktop);
    }

    private static long numero(Object valor) {
        return valor instanceof Number numero ? numero.longValue() : 0L;
    }

    private static LocalDateTime instante(Object valor) {
        if (valor instanceof LocalDateTime data) {
            return data;
        }
        if (valor instanceof java.sql.Timestamp marca) {
            return marca.toLocalDateTime();
        }
        return null;
    }

    /** Caminho da tela. /ranger não entra. Acima de 500 caracteres também não. */
    static String caminho(String bruto) {
        if (bruto == null) {
            return null;
        }
        String path = bruto.trim();
        int consulta = path.indexOf('?');
        if (consulta >= 0) {
            path = path.substring(0, consulta);
        }
        int ancora = path.indexOf('#');
        if (ancora >= 0) {
            path = path.substring(0, ancora);
        }
        if (path.length() > MAX_PATH || !path.startsWith("/")) {
            return null;
        }
        if (path.chars().anyMatch(ch -> ch < 32 || ch == 127)) {
            return null;
        }
        if (path.toLowerCase(Locale.ROOT).contains("/ranger")) {
            return null;
        }
        return path;
    }

    private static String visitante(String bruto) {
        if (bruto == null) {
            return null;
        }
        String id = bruto.trim().toLowerCase(Locale.ROOT);
        return UUID_V4.matcher(id).matches() ? id : null;
    }

    private static String origem(String source, String origem) {
        String valor = source == null || source.isBlank() ? origem : source;
        String curto = cortar(valor, MAX_ORIGEM);
        if (curto == null || curto.equalsIgnoreCase("direto")) {
            return null;
        }
        return curto.toLowerCase(Locale.ROOT);
    }

    private static String cortar(String valor, int maximo) {
        if (valor == null) {
            return null;
        }
        String limpo = valor.replaceAll("[\\p{Cntrl}]", "").trim();
        if (limpo.isEmpty()) {
            return null;
        }
        return limpo.length() <= maximo ? limpo : limpo.substring(0, maximo);
    }

    private static TipoDispositivo dispositivo(String valor) {
        return valor != null && valor.trim().equalsIgnoreCase("MOBILE")
                ? TipoDispositivo.MOBILE
                : TipoDispositivo.DESKTOP;
    }

    private static boolean robo(String userAgent) {
        return userAgent != null && ROBOS.matcher(userAgent).find();
    }

    private static String texto(JsonNode node, String campo) {
        JsonNode valor = node.get(campo);
        if (valor == null || valor.isNull() || !valor.isTextual()) {
            return null;
        }
        return valor.asText();
    }

    private static void exigirAdmin(Usuario usuario) {
        if (usuario == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faça login");
        }
        if (!usuario.isAdmin()) {
            // 400: o app trata 403 de sessão e desloga.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sem permissão de administrador");
        }
    }
}
