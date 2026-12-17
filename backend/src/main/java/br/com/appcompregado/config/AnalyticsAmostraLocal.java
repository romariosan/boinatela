package br.com.appcompregado.config;

import br.com.appcompregado.domain.SiteAccessLog;
import br.com.appcompregado.domain.enums.TipoDispositivo;
import br.com.appcompregado.repository.SiteAccessLogRepository;
import br.com.appcompregado.service.AnalyticsService;
import java.time.LocalDateTime;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Amostra só do perfil local (default), para o gráfico de /ranger/painel não abrir vazio.
 * Não roda em prod nem no perfil de teste.
 */
@Component
@Profile("default")
@Order
public class AnalyticsAmostraLocal implements CommandLineRunner {

    private static final String A = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaa1";
    private static final String B = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb2";
    private static final String C = "cccccccc-cccc-4ccc-8ccc-ccccccccccc3";
    private static final String D = "dddddddd-dddd-4ddd-8ddd-ddddddddddd4";
    private static final String E = "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeee5";

    private final SiteAccessLogRepository acessos;

    public AnalyticsAmostraLocal(SiteAccessLogRepository acessos) {
        this.acessos = acessos;
    }

    @Override
    public void run(String... args) {
        if (acessos.count() > 0) {
            return;
        }
        LocalDateTime agora = LocalDateTime.now(AnalyticsService.ZONA).withSecond(0).withNano(0);
        linha(A, "/tabs/tab1", "whatsapp", TipoDispositivo.MOBILE, agora, "https://wa.me/");
        linha(A, "/anuncio/15", "whatsapp", TipoDispositivo.MOBILE, noDia(agora, agora.minusMinutes(4)), "https://wa.me/");
        linha(A, "/tabs/tab2", "whatsapp", TipoDispositivo.MOBILE, noDia(agora, agora.minusHours(1)), "https://wa.me/");
        linha(B, "/tabs/tab1", "banner", TipoDispositivo.DESKTOP, noDia(agora, agora.minusMinutes(20)), "https://instagram.com/");
        linha(B, "/anuncio/15", "banner", TipoDispositivo.DESKTOP, noDia(agora, agora.minusMinutes(18)), "https://instagram.com/");
        linha(C, "/tabs/tab1", null, TipoDispositivo.MOBILE, noDia(agora, agora.minusMinutes(40)), null);

        LocalDateTime doisDias = agora.minusDays(2).withHour(15).withMinute(10);
        linha(D, "/tabs/tab1", "whatsapp", TipoDispositivo.MOBILE, doisDias, "https://wa.me/");
        linha(D, "/publicar", "whatsapp", TipoDispositivo.MOBILE, doisDias.plusMinutes(6), "https://wa.me/");

        linha(B, "/tabs/tab3", "banner", TipoDispositivo.DESKTOP, agora.minusDays(5).withHour(19).withMinute(5), "https://instagram.com/");

        LocalDateTime dezoito = agora.minusDays(18).withHour(7).withMinute(30);
        linha(E, "/tabs/tab1", "banner", TipoDispositivo.DESKTOP, dezoito, "https://instagram.com/");
        linha(E, "/anuncio/22", null, TipoDispositivo.MOBILE, dezoito.plusMinutes(8), null);
    }

    /** Não deixa um acesso “de hoje” cair no dia anterior quando o relógio está no começo da madrugada. */
    private static LocalDateTime noDia(LocalDateTime agora, LocalDateTime candidato) {
        LocalDateTime inicio = agora.toLocalDate().atStartOfDay();
        return candidato.isBefore(inicio) ? inicio.plusMinutes(5) : candidato;
    }

    private void linha(
            String visitor,
            String path,
            String source,
            TipoDispositivo device,
            LocalDateTime quando,
            String referrer) {
        SiteAccessLog item = new SiteAccessLog();
        item.setVisitorId(visitor);
        item.setPath(path);
        item.setSource(source);
        item.setDeviceType(device);
        item.setCreatedAt(quando);
        item.setReferrer(referrer);
        acessos.save(item);
    }
}
