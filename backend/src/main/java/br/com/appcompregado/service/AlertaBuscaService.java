package br.com.appcompregado.service;

import br.com.appcompregado.domain.AlertaBusca;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.repository.AlertaBuscaRepository;
import br.com.appcompregado.web.dto.AlertaBuscaRequest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AlertaBuscaService {

    static final int MAXIMO_POR_NUMERO = 5;

    static final String LIMITE_MENSAGEM =
            "Você já tem 5 radares. Exclua um para cadastrar outro. O limite máximo é 5.";

    private final AlertaBuscaRepository alertas;

    public AlertaBuscaService(AlertaBuscaRepository alertas) {
        this.alertas = alertas;
    }

    /** O aviso sai no WhatsApp da conta logada. O corpo não escolhe o número. */
    @Transactional
    public AlertaBusca criar(Usuario usuario, AlertaBuscaRequest pedido) {
        if (usuario == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Entre de novo para ativar o radar.");
        }
        String whatsapp = AuthService.normalizarWhatsapp(usuario.getWhatsapp());
        if (!PhoneUtils.celularBrasileiro(whatsapp)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A conta não tem um celular válido.");
        }
        String raca = limpar(pedido.raca());
        String categoria = limpar(pedido.categoriaPilar());
        String cidade = cidadeGravada(pedido.cidade());
        if (raca.isEmpty() && categoria.isEmpty() && cidade.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escolha uma raça, categoria ou cidade.");
        }
        return alertas.findByWhatsappAndRacaAndCategoriaPilarAndCidade(whatsapp, raca, categoria, cidade)
                .map(this::reativar)
                .orElseGet(() -> novo(whatsapp, raca, categoria, cidade));
    }

    @Transactional
    public void excluir(Usuario usuario, Long id) {
        String whatsapp = whatsappDaConta(usuario);
        AlertaBusca alerta = alertas.findById(id)
                .filter(item -> PhoneUtils.mesmoNumero(item.getWhatsapp(), whatsapp))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Radar não encontrado."));
        alertas.delete(alerta);
    }

    @Transactional(readOnly = true)
    public List<AlertaBusca> listar(Usuario usuario) {
        return alertas.findByWhatsappOrderByDataCriacaoDesc(whatsappDaConta(usuario));
    }

    @Transactional
    public AlertaBusca definirAtivo(Usuario usuario, Long id, boolean ativo) {
        String whatsapp = whatsappDaConta(usuario);
        AlertaBusca alerta = alertas.findById(id)
                .filter(item -> PhoneUtils.mesmoNumero(item.getWhatsapp(), whatsapp))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Radar não encontrado."));
        alerta.setAtivo(ativo);
        return alerta;
    }

    private AlertaBusca reativar(AlertaBusca existente) {
        existente.setAtivo(true);
        return existente;
    }

    private void garantirVaga(String whatsapp) {
        if (alertas.countByWhatsapp(whatsapp) >= MAXIMO_POR_NUMERO) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, LIMITE_MENSAGEM);
        }
    }

    private static String whatsappDaConta(Usuario usuario) {
        String whatsapp = AuthService.normalizarWhatsapp(usuario.getWhatsapp());
        if (!PhoneUtils.celularBrasileiro(whatsapp)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A conta não tem um celular válido.");
        }
        return whatsapp;
    }

    private AlertaBusca novo(String whatsapp, String raca, String categoria, String cidade) {
        garantirVaga(whatsapp);
        AlertaBusca alerta = new AlertaBusca();
        alerta.setWhatsapp(whatsapp);
        alerta.setRaca(raca);
        alerta.setCategoriaPilar(categoria);
        alerta.setCidade(cidade);
        alerta.setAtivo(true);
        alerta.setDataCriacao(LocalDateTime.now());
        return alertas.save(alerta);
    }

    private static String limpar(String valor) {
        return valor == null ? "" : valor.trim();
    }

    /**
     * "" = qualquer cidade de qualquer estado.
     * "GO" = todas as cidades daquela UF (a sigla da busca, não o município Goiás).
     * "Cidade - UF" = só aquele município. "Goiás - GO" continua a cidade de Goiás.
     */
    static String cidadeGravada(String valor) {
        String cidade = limpar(valor);
        if (cidade.isEmpty() || fraseSemMunicipio(cidade)) {
            return "";
        }
        Matcher municipio = MUNICIPIO.matcher(cidade);
        if (municipio.matches()) {
            return municipio.group(1) + " - " + municipio.group(2).toUpperCase(Locale.ROOT);
        }
        return UnidadesFederativas.siglaSeEstado(cidade).orElse(cidade);
    }

    /**
     * Alerta sem lugar casa com qualquer cidade "Cidade - UF".
     * Sigla casa com o sufixo da UF, inclusive "Goiás - GO", e não com outra UF.
     * Município casa só com ele mesmo.
     */
    static boolean combina(String cidadeAlerta, String cidadeAnuncio) {
        String anuncio = limpar(cidadeAnuncio);
        if (!cidadeCoberta(anuncio)) {
            return false;
        }
        String alerta = cidadeGravada(cidadeAlerta);
        if (alerta.isEmpty()) {
            return true;
        }
        if (UnidadesFederativas.ehSigla(alerta)) {
            return sufixoUf(anuncio).equalsIgnoreCase(alerta);
        }
        return alerta.equalsIgnoreCase(anuncio);
    }

    private static boolean cidadeCoberta(String cidade) {
        return UnidadesFederativas.ehSigla(sufixoUf(cidade));
    }

    private static String sufixoUf(String cidade) {
        Matcher municipio = MUNICIPIO.matcher(cidade);
        return municipio.matches() ? municipio.group(2).toUpperCase(Locale.ROOT) : "";
    }

    private static boolean fraseSemMunicipio(String cidade) {
        return SEM_MUNICIPIO.contains(UnidadesFederativas.semAcento(cidade));
    }

    /** Frases da busca que não são UF nem município. A sigla "GO" não entra. */
    private static final Set<String> SEM_MUNICIPIO = Set.of(
            "todo o estado",
            "todas as cidades",
            "qualquer cidade",
            "entorno",
            "entorno do df",
            "entorno df");

    private static final Pattern MUNICIPIO = Pattern.compile("^(.*\\S) - ([A-Za-z]{2})$");
}
