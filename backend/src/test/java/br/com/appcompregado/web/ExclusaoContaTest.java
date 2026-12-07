package br.com.appcompregado.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.appcompregado.domain.AlertaBusca;
import br.com.appcompregado.domain.Anuncio;
import br.com.appcompregado.domain.Aviso;
import br.com.appcompregado.domain.CadastroPendente;
import br.com.appcompregado.domain.CodigoOtp;
import br.com.appcompregado.domain.CodigoRecuperacao;
import br.com.appcompregado.domain.DispositivoToken;
import br.com.appcompregado.domain.GrupoWhatsapp;
import br.com.appcompregado.domain.LeadContato;
import br.com.appcompregado.domain.LeadConversa;
import br.com.appcompregado.domain.MensagemSaida;
import br.com.appcompregado.domain.RadarNovidade;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.domain.enums.Aptidao;
import br.com.appcompregado.domain.enums.CategoriaAnimal;
import br.com.appcompregado.domain.enums.ChipMensagem;
import br.com.appcompregado.domain.enums.Raca;
import br.com.appcompregado.domain.enums.StatusMensagem;
import br.com.appcompregado.domain.enums.TipoVenda;
import br.com.appcompregado.repository.AlertaBuscaRepository;
import br.com.appcompregado.repository.AnuncioRepository;
import br.com.appcompregado.repository.AvisoRepository;
import br.com.appcompregado.repository.CadastroPendenteRepository;
import br.com.appcompregado.repository.CodigoOtpRepository;
import br.com.appcompregado.repository.CodigoRecuperacaoRepository;
import br.com.appcompregado.repository.DispositivoTokenRepository;
import br.com.appcompregado.repository.GrupoWhatsappRepository;
import br.com.appcompregado.repository.LeadContatoRepository;
import br.com.appcompregado.repository.LeadConversaRepository;
import br.com.appcompregado.repository.MensagemSaidaRepository;
import br.com.appcompregado.repository.RadarNovidadeRepository;
import br.com.appcompregado.repository.UsuarioRepository;
import br.com.appcompregado.security.JwtService;
import br.com.appcompregado.service.ExclusaoContaService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExclusaoContaTest {

    private static final String DONO = "61990011001";
    private static final String OUTRO = "61990011002";
    private static final String TERCEIRO = "61990011003";
    private static final String COMPRADOR = "61990011004";
    private static final String GRUPO = "grupo-teste-exclusao@g.us";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwt;

    @Autowired
    private ExclusaoContaService exclusao;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private AnuncioRepository anuncios;

    @Autowired
    private AvisoRepository avisos;

    @Autowired
    private RadarNovidadeRepository novidades;

    @Autowired
    private AlertaBuscaRepository alertas;

    @Autowired
    private DispositivoTokenRepository dispositivos;

    @Autowired
    private CadastroPendenteRepository cadastros;

    @Autowired
    private CodigoOtpRepository otps;

    @Autowired
    private CodigoRecuperacaoRepository recuperacoes;

    @Autowired
    private LeadContatoRepository leadsContato;

    @Autowired
    private LeadConversaRepository leadsConversa;

    @Autowired
    private MensagemSaidaRepository mensagens;

    @Autowired
    private GrupoWhatsappRepository grupos;

    @AfterEach
    void limpar() {
        for (String whatsapp : List.of(DONO, OUTRO, TERCEIRO)) {
            usuarios.findByWhatsapp(whatsapp).ifPresent(exclusao::excluir);
        }
        grupos.findByWhatsappJid(GRUPO).ifPresent(grupos::delete);
    }

    @Test
    void donoApagaAPropriaContaEOsDadosDoOutroFicam() throws Exception {
        Usuario dono = usuario(DONO, "Dono");
        Usuario outro = usuario(OUTRO, "Outro");
        usuario(TERCEIRO, "Terceiro");

        Anuncio doDono = anuncio(dono, "Lote do dono", DONO, "Descrição do dono");
        Anuncio doOutro = anuncio(outro, "Lote do outro", DONO, "Procura o " + DONO + " na fazenda");
        doDono.getFotos().add("http://localhost/uploads/foto-dono.jpg");
        doOutro.getFotos().add("http://localhost/uploads/foto-outro.jpg");
        doDono = anuncios.save(doDono);
        doOutro = anuncios.save(doOutro);

        AlertaBusca alertaDono = alerta(DONO);
        AlertaBusca alertaOutro = alerta(OUTRO);
        aviso(DONO, doDono.getId(), alertaDono.getId(), "Aviso do dono");
        aviso(OUTRO, doDono.getId(), alertaOutro.getId(), "Aviso apontando o lote do dono");
        aviso(OUTRO, doOutro.getId(), alertaOutro.getId(), "Aviso do outro");
        novidade(DONO, doDono.getId(), "Novidade do dono");
        novidade(OUTRO, doDono.getId(), "Novidade do lote do dono");
        novidade(OUTRO, doOutro.getId(), "Novidade do outro");
        dispositivo(DONO, "token-dono-exclusao");
        dispositivo(OUTRO, "token-outro-exclusao");
        cadastro(DONO);
        otp(DONO);
        recuperacao(dono);
        recuperacao(outro);

        LeadContato noLoteDoDono = new LeadContato();
        noLoteDoDono.setAnuncio(doDono);
        noLoteDoDono.setWhatsapp(COMPRADOR);
        noLoteDoDono.setDataCriacao(LocalDateTime.now());
        leadsContato.save(noLoteDoDono);

        LeadContato interesseDoDono = new LeadContato();
        interesseDoDono.setAnuncio(doOutro);
        interesseDoDono.setWhatsapp(DONO);
        interesseDoDono.setDataCriacao(LocalDateTime.now());
        leadsContato.save(interesseDoDono);

        LeadContato interesseDoComprador = new LeadContato();
        interesseDoComprador.setAnuncio(doOutro);
        interesseDoComprador.setWhatsapp(COMPRADOR);
        interesseDoComprador.setDataCriacao(LocalDateTime.now());
        leadsContato.save(interesseDoComprador);

        LeadConversa conversaDoDono = conversa(doDono, DONO);
        conversa(doOutro, OUTRO);
        mensagem(DONO, "Código para " + DONO, conversaDoDono);
        mensagem(TERCEIRO, "O telefone " + DONO + " pediu o lote", null);

        if (grupos.findByWhatsappJid(GRUPO).isEmpty()) {
            GrupoWhatsapp grupo = new GrupoWhatsapp();
            grupo.setWhatsappJid(GRUPO);
            grupo.setNomeGrupo("Grupo de teste");
            grupo.setCidadePadrao("Formosa - GO");
            grupo.setUfPadrao("GO");
            grupos.save(grupo);
        }

        String tokenDono = jwt.gerarToken(dono);
        String tokenOutro = jwt.gerarToken(outro);

        mvc.perform(delete("/api/auth/conta").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDono))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensagem").value("Conta excluída."));

        assertThat(usuarios.findByWhatsapp(DONO)).isEmpty();
        assertThat(anuncios.findById(doDono.getId())).isEmpty();
        assertThat(fotos(doDono.getId())).isZero();
        assertThat(alertas.countByWhatsapp(DONO)).isZero();
        assertThat(avisos.findTop50ByWhatsappOrderByCriadaEmDesc(DONO)).isEmpty();
        assertThat(novidades.findTop30ByWhatsappOrderByCriadaEmDesc(DONO)).isEmpty();
        assertThat(dispositivos.findByWhatsapp(DONO)).isEmpty();
        assertThat(cadastros.findFirstByWhatsappOrderByDataCriacaoDesc(DONO)).isEmpty();
        assertThat(otps.findFirstByTelefoneOrderByDataCriacaoDesc(DONO)).isEmpty();
        assertThat(leadsContato.countByAnuncioId(doDono.getId())).isZero();
        assertThat(leadsConversa.findByAnuncioId(doDono.getId())).isEmpty();

        assertThat(usuarios.findByWhatsapp(OUTRO)).isPresent();
        assertThat(anuncios.findById(doOutro.getId())).isPresent();
        Anuncio loteQueFicou = anuncios.findById(doOutro.getId()).orElseThrow();
        assertThat(loteQueFicou.getTelefoneVendedorOriginal()).isNull();
        assertThat(loteQueFicou.getDescricao()).doesNotContain(DONO);
        assertThat(loteQueFicou.getTitulo()).isEqualTo("Lote do outro");
        assertThat(alertas.countByWhatsapp(OUTRO)).isEqualTo(1);
        assertThat(avisos.findTop50ByWhatsappOrderByCriadaEmDesc(OUTRO))
                .extracting(Aviso::getTitulo)
                .containsExactly("Aviso do outro");
        assertThat(novidades.findTop30ByWhatsappOrderByCriadaEmDesc(OUTRO))
                .extracting(RadarNovidade::getTitulo)
                .containsExactly("Novidade do outro");
        assertThat(dispositivos.findByWhatsapp(OUTRO)).hasSize(1);
        assertThat(recuperacoes.findFirstByUsuarioOrderByDataCriacaoDesc(outro)).isPresent();
        assertThat(leadsConversa.findByAnuncioId(doOutro.getId())).isPresent();
        assertThat(whatsappsDoLead(doOutro.getId())).containsExactly(COMPRADOR);
        assertThat(mensagens.findAll())
                .filteredOn(m -> TERCEIRO.equals(m.getTelefone()))
                .singleElement()
                .extracting(MensagemSaida::getTexto)
                .asString()
                .doesNotContain(DONO);
        assertThat(grupos.findByWhatsappJid(GRUPO)).isPresent();

        mvc.perform(get("/api/anuncios/meus").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDono))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/anuncios/meus").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOutro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].titulo").value("Lote do outro"));
    }

    @Test
    void semLoginOuTokenInvalidoNaoExclui() throws Exception {
        mvc.perform(delete("/api/auth/conta")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/auth/conta").header(HttpHeaders.AUTHORIZATION, "Bearer token-invalido"))
                .andExpect(status().isForbidden());
    }

    private int fotos(Long anuncioId) {
        Integer total = jdbc.queryForObject(
                "select count(*) from anuncio_foto where anuncio_id = ?", Integer.class, anuncioId);
        return total == null ? 0 : total;
    }

    private List<String> whatsappsDoLead(Long anuncioId) {
        return jdbc.queryForList("select whatsapp from lead_contato where anuncio_id = ?", String.class, anuncioId);
    }

    private Usuario usuario(String whatsapp, String nome) {
        return usuarios.findByWhatsapp(whatsapp).orElseGet(() -> {
            Usuario novo = new Usuario();
            novo.setNome(nome);
            novo.setWhatsapp(whatsapp);
            novo.setSenha("x");
            return usuarios.save(novo);
        });
    }

    private Anuncio anuncio(Usuario vendedor, String titulo, String telefoneOriginal, String descricao) {
        Anuncio anuncio = new Anuncio();
        anuncio.setTitulo(titulo);
        anuncio.setDescricao(descricao);
        anuncio.setPreco(new BigDecimal("2500.00"));
        anuncio.setCidade("Formosa - GO");
        anuncio.setCategoriaAnimal(CategoriaAnimal.GARROTE);
        anuncio.setAptidao(Aptidao.CORTE);
        anuncio.setRaca(Raca.NELORE);
        anuncio.setTipoVenda(TipoVenda.CABECA);
        anuncio.setTelefoneVendedorOriginal(telefoneOriginal);
        anuncio.setVendedor(vendedor);
        return anuncio;
    }

    private AlertaBusca alerta(String whatsapp) {
        AlertaBusca alerta = new AlertaBusca();
        alerta.setWhatsapp(whatsapp);
        alerta.setRaca("NELORE");
        alerta.setCategoriaPilar("GARROTE");
        alerta.setCidade("Formosa - GO");
        alerta.setDataCriacao(LocalDateTime.now());
        return alertas.save(alerta);
    }

    private void aviso(String whatsapp, Long anuncioId, Long alertaId, String titulo) {
        Aviso aviso = new Aviso();
        aviso.setWhatsapp(whatsapp);
        aviso.setAnuncioId(anuncioId);
        aviso.setAlertaId(alertaId);
        aviso.setTitulo(titulo);
        aviso.setCidade("Formosa - GO");
        aviso.setCriadaEm(LocalDateTime.now());
        avisos.save(aviso);
    }

    private void novidade(String whatsapp, Long anuncioId, String titulo) {
        RadarNovidade novidade = new RadarNovidade();
        novidade.setWhatsapp(whatsapp);
        novidade.setAnuncioId(anuncioId);
        novidade.setTitulo(titulo);
        novidade.setCidade("Formosa - GO");
        novidade.setCriadaEm(LocalDateTime.now());
        novidades.save(novidade);
    }

    private void dispositivo(String whatsapp, String token) {
        dispositivos.findByToken(token).ifPresent(dispositivos::delete);
        DispositivoToken aparelho = new DispositivoToken();
        aparelho.setWhatsapp(whatsapp);
        aparelho.setToken(token);
        aparelho.setPlataforma("android");
        aparelho.setAtualizadoEm(LocalDateTime.now());
        dispositivos.save(aparelho);
    }

    private void cadastro(String whatsapp) {
        CadastroPendente pendente = new CadastroPendente();
        pendente.setNome("Pendente");
        pendente.setWhatsapp(whatsapp);
        pendente.setSenhaHash("hash");
        pendente.setCodigoHash("hash");
        pendente.setDataCriacao(LocalDateTime.now());
        pendente.setDataExpiracao(LocalDateTime.now().plusMinutes(10));
        cadastros.save(pendente);
    }

    private void otp(String telefone) {
        CodigoOtp codigo = new CodigoOtp();
        codigo.setTelefone(telefone);
        codigo.setCodigoHash("hash");
        codigo.setDataCriacao(LocalDateTime.now());
        codigo.setDataExpiracao(LocalDateTime.now().plusMinutes(10));
        otps.save(codigo);
    }

    private void recuperacao(Usuario usuario) {
        CodigoRecuperacao codigo = new CodigoRecuperacao();
        codigo.setUsuario(usuario);
        codigo.setWhatsapp(usuario.getWhatsapp());
        codigo.setCodigoHash("hash");
        codigo.setDataCriacao(LocalDateTime.now());
        codigo.setDataExpiracao(LocalDateTime.now().plusMinutes(10));
        recuperacoes.save(codigo);
    }

    private LeadConversa conversa(Anuncio anuncio, String telefone) {
        LeadConversa conversa = new LeadConversa();
        conversa.setAnuncio(anuncio);
        conversa.setTelefone(telefone);
        conversa.setDataCaptura(LocalDateTime.now());
        conversa.setDataUltimaInteracao(LocalDateTime.now());
        conversa.setUltimaEntrada("me chama no " + DONO);
        return leadsConversa.save(conversa);
    }

    private void mensagem(String telefone, String texto, LeadConversa lead) {
        MensagemSaida mensagem = new MensagemSaida();
        mensagem.setChip(ChipMensagem.SISTEMA);
        mensagem.setTelefone(telefone);
        mensagem.setTexto(texto);
        mensagem.setStatus(StatusMensagem.PENDENTE);
        mensagem.setCriadaEm(LocalDateTime.now());
        mensagem.setExpiraEm(LocalDateTime.now().plusHours(1));
        mensagem.setLead(lead);
        mensagens.save(mensagem);
    }
}
