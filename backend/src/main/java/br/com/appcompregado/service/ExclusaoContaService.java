package br.com.appcompregado.service;

import br.com.appcompregado.domain.Anuncio;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.repository.AlertaBuscaRepository;
import br.com.appcompregado.repository.AnuncioRepository;
import br.com.appcompregado.repository.AvisoRepository;
import br.com.appcompregado.repository.CadastroPendenteRepository;
import br.com.appcompregado.repository.CodigoOtpRepository;
import br.com.appcompregado.repository.CodigoRecuperacaoRepository;
import br.com.appcompregado.repository.DispositivoTokenRepository;
import br.com.appcompregado.repository.LeadContatoRepository;
import br.com.appcompregado.repository.LeadConversaRepository;
import br.com.appcompregado.repository.MensagemSaidaRepository;
import br.com.appcompregado.repository.RadarNovidadeRepository;
import br.com.appcompregado.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/**
 * Apaga a conta de quem está logado e os dados pessoais desse WhatsApp.
 * Não mexe em grupo, configuração do WhatsApp nem anúncio de outra pessoa.
 */
@Service
public class ExclusaoContaService {

    private final UsuarioRepository usuarios;
    private final AnuncioRepository anuncios;
    private final AvisoRepository avisos;
    private final RadarNovidadeRepository novidades;
    private final AlertaBuscaRepository alertas;
    private final DispositivoTokenRepository dispositivos;
    private final CadastroPendenteRepository cadastros;
    private final CodigoOtpRepository otps;
    private final CodigoRecuperacaoRepository recuperacoes;
    private final LeadContatoRepository leadsContato;
    private final LeadConversaRepository leadsConversa;
    private final MensagemSaidaRepository mensagens;
    private final ArmazenamentoLocalService armazenamento;
    private final EntityManager em;

    public ExclusaoContaService(
            UsuarioRepository usuarios,
            AnuncioRepository anuncios,
            AvisoRepository avisos,
            RadarNovidadeRepository novidades,
            AlertaBuscaRepository alertas,
            DispositivoTokenRepository dispositivos,
            CadastroPendenteRepository cadastros,
            CodigoOtpRepository otps,
            CodigoRecuperacaoRepository recuperacoes,
            LeadContatoRepository leadsContato,
            LeadConversaRepository leadsConversa,
            MensagemSaidaRepository mensagens,
            ArmazenamentoLocalService armazenamento,
            EntityManager em) {
        this.usuarios = usuarios;
        this.anuncios = anuncios;
        this.avisos = avisos;
        this.novidades = novidades;
        this.alertas = alertas;
        this.dispositivos = dispositivos;
        this.cadastros = cadastros;
        this.otps = otps;
        this.recuperacoes = recuperacoes;
        this.leadsContato = leadsContato;
        this.leadsConversa = leadsConversa;
        this.mensagens = mensagens;
        this.armazenamento = armazenamento;
        this.em = em;
    }

    @Transactional
    public void excluir(Usuario autenticado) {
        if (autenticado == null || autenticado.getId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Entre para excluir a conta.");
        }
        Usuario conta = usuarios.findById(autenticado.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Conta não encontrada."));
        Long id = conta.getId();
        List<String> numeros = numeros(conta.getWhatsapp());
        List<Anuncio> meus = anuncios.doVendedor(id);
        List<Long> anuncioIds = meus.stream().map(Anuncio::getId).toList();
        List<String> fotos = new ArrayList<>();
        for (Anuncio anuncio : meus) {
            if (anuncio.getUrlFotoPrincipal() != null) {
                fotos.add(anuncio.getUrlFotoPrincipal());
            }
            fotos.addAll(anuncio.getFotos());
        }

        em.flush();
        em.clear();

        if (!numeros.isEmpty()) {
            avisos.deleteByWhatsappIn(numeros);
            novidades.deleteByWhatsappIn(numeros);
            alertas.deleteByWhatsappIn(numeros);
            dispositivos.deleteByWhatsappIn(numeros);
            cadastros.deleteByWhatsappIn(numeros);
            otps.deleteByTelefoneIn(numeros);
            leadsContato.deleteByWhatsappIn(numeros);
            mensagens.deleteByTelefoneIn(numeros);
        }
        if (!anuncioIds.isEmpty()) {
            avisos.deleteByAnuncioIdIn(anuncioIds);
            novidades.deleteByAnuncioIdIn(anuncioIds);
            leadsContato.deleteByAnuncioIdIn(anuncioIds);
        }

        LinkedHashSet<Long> conversas = new LinkedHashSet<>();
        if (!numeros.isEmpty()) {
            conversas.addAll(leadsConversa.idsPorTelefone(numeros));
        }
        if (!anuncioIds.isEmpty()) {
            conversas.addAll(leadsConversa.idsPorAnuncio(anuncioIds));
        }
        if (!conversas.isEmpty()) {
            mensagens.deleteByLeadIdIn(conversas);
            leadsConversa.deleteByIdIn(conversas);
        }

        recuperacoes.deleteByUsuarioId(id);
        if (!numeros.isEmpty()) {
            recuperacoes.deleteByWhatsappIn(numeros);
            anuncios.esquecerTelefoneAlheio(numeros, id);
            for (String numero : numeros) {
                if (numero.length() >= 10) {
                    anuncios.esquecerNumeroNaDescricao(numero);
                    mensagens.esquecerNumeroNoTexto(numero);
                    leadsConversa.esquecerNumeroNaEntrada(numero);
                }
            }
        }

        if (!anuncioIds.isEmpty()) {
            for (Long anuncioId : anuncioIds) {
                em.createNativeQuery("delete from anuncio_foto where anuncio_id = ?1")
                        .setParameter(1, anuncioId)
                        .executeUpdate();
            }
            em.createQuery("delete from Anuncio a where a.vendedor.id = :vendedorId")
                    .setParameter("vendedorId", id)
                    .executeUpdate();
        }
        usuarios.deleteById(id);
        apagarFotosDepoisDoCommit(fotos);
    }

    /** Número gravado e as formas antigas (com DDI e sem o nono dígito), para não sobrar telefone. */
    static List<String> numeros(String whatsapp) {
        LinkedHashSet<String> todos = new LinkedHashSet<>();
        String canonico = PhoneUtils.normalizar(whatsapp);
        if (!canonico.isBlank()) {
            todos.add(canonico);
            todos.add("55" + canonico);
        }
        if (whatsapp != null && !whatsapp.isBlank()) {
            todos.add(whatsapp.trim());
        }
        for (String legado : PhoneUtils.variantesLegadas(whatsapp)) {
            todos.add(legado);
            todos.add("55" + legado);
        }
        todos.removeIf(numero -> numero == null || numero.isBlank());
        return List.copyOf(todos);
    }

    private void apagarFotosDepoisDoCommit(Collection<String> fotos) {
        if (fotos.isEmpty() || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        List<String> copiadas = List.copyOf(fotos);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                copiadas.forEach(armazenamento::remover);
            }
        });
    }
}
