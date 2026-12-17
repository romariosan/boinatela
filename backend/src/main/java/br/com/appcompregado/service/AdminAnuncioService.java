package br.com.appcompregado.service;

import br.com.appcompregado.domain.Anuncio;
import br.com.appcompregado.domain.Usuario;
import br.com.appcompregado.domain.enums.AnuncioStatus;
import br.com.appcompregado.domain.enums.StatusContato;
import br.com.appcompregado.domain.enums.StatusProcessamento;
import br.com.appcompregado.domain.enums.StatusPublicacao;
import br.com.appcompregado.repository.AnuncioRepository;
import br.com.appcompregado.repository.AvisoRepository;
import br.com.appcompregado.repository.LeadContatoRepository;
import br.com.appcompregado.repository.LeadConversaRepository;
import br.com.appcompregado.repository.MensagemSaidaRepository;
import br.com.appcompregado.repository.RadarNovidadeRepository;
import br.com.appcompregado.web.dto.AdminAnuncioCriarRequest;
import br.com.appcompregado.web.dto.AdminAnuncioEditarRequest;
import br.com.appcompregado.web.dto.AdminAnuncioResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminAnuncioService {

    private final AnuncioRepository anuncios;
    private final LeadContatoRepository leads;
    private final LeadConversaRepository conversas;
    private final MensagemSaidaRepository mensagens;
    private final AvisoRepository avisos;
    private final RadarNovidadeRepository novidades;
    private final ArmazenamentoLocalService armazenamento;

    public AdminAnuncioService(
            AnuncioRepository anuncios,
            LeadContatoRepository leads,
            LeadConversaRepository conversas,
            MensagemSaidaRepository mensagens,
            AvisoRepository avisos,
            RadarNovidadeRepository novidades,
            ArmazenamentoLocalService armazenamento) {
        this.anuncios = anuncios;
        this.leads = leads;
        this.conversas = conversas;
        this.mensagens = mensagens;
        this.avisos = avisos;
        this.novidades = novidades;
        this.armazenamento = armazenamento;
    }

    @Transactional(readOnly = true)
    public List<AdminAnuncioResponse> listarTodos(Usuario admin) {
        exigirAdmin(admin);
        return anuncios.findTodosComVendedor().stream().map(AdminAnuncioResponse::from).toList();
    }

    /**
     * Cria o anúncio na conta do administrador, sem o limite gratuito nem a confirmação de WhatsApp
     * exigidos na publicação do app. Com foto, já entra na vitrine; sem foto, fica pendente.
     */
    @Transactional
    public AdminAnuncioResponse criar(Usuario admin, AdminAnuncioCriarRequest body) {
        return criar(admin, body, List.of());
    }

    /**
     * Com arquivo, a foto vai para o mesmo armazenamento de {@code anuncio_foto} da publicação do app.
     * Sem arquivo, continua valendo {@code urlFoto}.
     */
    @Transactional
    public AdminAnuncioResponse criar(Usuario admin, AdminAnuncioCriarRequest body, List<MultipartFile> imagens) {
        exigirAdmin(admin);
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Corpo obrigatório");
        }
        String titulo = textoObrigatorio(body.titulo(), "Informe o título");
        if (titulo.length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Título muito longo");
        }
        String descricao = body.descricao() == null ? "" : body.descricao().trim();
        if (descricao.length() > 4000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Descrição muito longa");
        }
        if (body.preco() == null || body.preco().compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um preço válido");
        }
        if (body.categoriaAnimal() == null || body.aptidao() == null || body.raca() == null || body.tipoVenda() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe categoria, aptidão, raça e tipo de venda");
        }
        if (body.quantidade() != null && body.quantidade() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantidade inválida");
        }
        String cidade = cidadeComUf(body.cidade());
        String foto = fotoDoPedido(body.urlFoto(), imagens);

        Anuncio anuncio = new Anuncio();
        anuncio.setTitulo(titulo);
        anuncio.setDescricao(descricao);
        anuncio.setPreco(body.preco());
        anuncio.setCidade(cidade);
        anuncio.setUf(ufDe(cidade));
        anuncio.setQuantidade(body.quantidade());
        anuncio.setCategoriaAnimal(body.categoriaAnimal());
        anuncio.setAptidao(body.aptidao());
        anuncio.setRaca(body.raca());
        anuncio.setTipoVenda(body.tipoVenda());
        anuncio.setStatus(AnuncioStatus.ATIVO);
        anuncio.setAtivo(true);
        anuncio.setVendedor(admin);
        anuncio.setReivindicado(true);
        anuncio.setStatusContato(StatusContato.REIVINDICADO);
        if (foto == null) {
            anuncio.setStatusProcessamento(StatusProcessamento.RASCUNHO_SEM_FOTO);
            anuncio.setStatusPublicacao(StatusPublicacao.PENDENTE);
        } else {
            anuncio.setUrlFotoPrincipal(foto);
            anuncio.getFotos().add(foto);
            anuncio.setStatusProcessamento(StatusProcessamento.PUBLICADO);
            anuncio.setStatusPublicacao(StatusPublicacao.APROVADO);
        }
        String whatsapp = whatsappOuNulo(body.whatsapp());
        if (whatsapp != null) {
            anuncio.setTelefoneVendedorOriginal(whatsapp);
        }
        return AdminAnuncioResponse.from(anuncios.save(anuncio));
    }

    @Transactional
    public void excluir(Usuario admin, Long id) {
        exigirAdmin(admin);
        if (anuncios.findByIdWithVendedor(id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Anúncio não encontrado");
        }
        avisos.deleteByAnuncioIdIn(List.of(id));
        novidades.deleteByAnuncioIdIn(List.of(id));
        leads.deleteByAnuncioId(id);
        List<Long> conversaIds = conversas.idsPorAnuncio(List.of(id));
        if (!conversaIds.isEmpty()) {
            mensagens.deleteByLeadIdIn(conversaIds);
            conversas.deleteByIdIn(conversaIds);
        }
        Anuncio anuncio = anuncios.findByIdWithVendedor(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Anúncio não encontrado"));
        anuncios.delete(anuncio);
    }

    @Transactional(readOnly = true)
    public List<AdminAnuncioResponse> pendentesModeracao(Usuario admin) {
        exigirAdmin(admin);
        return anuncios.findPendentesPublicacao().stream().map(AdminAnuncioResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<AdminAnuncioResponse> pendentesContato(Usuario admin) {
        exigirAdmin(admin);
        return anuncios.findAprovadosNaoContatados().stream().map(AdminAnuncioResponse::from).toList();
    }

    @Transactional
    public AdminAnuncioResponse alterarPublicacao(Usuario admin, Long id, StatusPublicacao status) {
        exigirAdmin(admin);
        if (status != StatusPublicacao.APROVADO && status != StatusPublicacao.REJEITADO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use APROVADO ou REJEITADO");
        }
        Anuncio anuncio = anuncios.findByIdWithVendedor(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Anúncio não encontrado"));
        if (status == StatusPublicacao.APROVADO) {
            // Legado SEM_CIDADE / vazio / A confirmar → "Local a combinar" (vale na vitrine).
            String cidadeAtual = anuncio.getCidade();
            if (cidadeAtual == null
                    || cidadeAtual.isBlank()
                    || cidadeAtual.trim().equalsIgnoreCase("SEM_CIDADE")
                    || cidadeAtual.trim().toLowerCase().startsWith("a confirmar")) {
                anuncio.setCidade(CidadesGoias.SEM_CIDADE);
            }
            if (!br.com.appcompregado.repository.AnuncioBusca.temProva(
                    anuncio.getUrlFotoPrincipal(), anuncio.getCidade())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Não dá para aprovar para a vitrine: falta foto");
            }
        }
        anuncio.setStatusPublicacao(status);
        if (status == StatusPublicacao.APROVADO
                && anuncio.getStatusContato() == null) {
            anuncio.setStatusContato(StatusContato.NAO_CONTATADO);
        }
        return AdminAnuncioResponse.from(anuncios.save(anuncio));
    }

    @Transactional
    public AdminAnuncioResponse alterarContato(Usuario admin, Long id, StatusContato status) {
        exigirAdmin(admin);
        if (status != StatusContato.CONTATADO && status != StatusContato.NAO_CONTATADO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use CONTATADO ou NAO_CONTATADO");
        }
        Anuncio anuncio = anuncios.findByIdWithVendedor(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Anúncio não encontrado"));
        if (anuncio.getStatusPublicacao() != StatusPublicacao.APROVADO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Só anúncio aprovado entra na prospecção");
        }
        anuncio.setStatusContato(status);
        return AdminAnuncioResponse.from(anuncios.save(anuncio));
    }

    /**
     * Edita campos do lote sem mudar status de publicação/contato.
     * Cidade em branco ou legado SEM_CIDADE vira {@link CidadesGoias#SEM_CIDADE}.
     */
    @Transactional
    public AdminAnuncioResponse editar(Usuario admin, Long id, AdminAnuncioEditarRequest body) {
        exigirAdmin(admin);
        if (body == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Corpo obrigatório");
        }
        Anuncio anuncio = anuncios.findByIdWithVendedor(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Anúncio não encontrado"));
        if (body.titulo() != null) {
            String titulo = body.titulo().trim();
            if (titulo.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Título não pode ficar vazio");
            }
            anuncio.setTitulo(titulo);
        }
        if (body.descricao() != null) {
            anuncio.setDescricao(body.descricao().trim());
        }
        if (body.preco() != null) {
            if (body.preco().compareTo(BigDecimal.ZERO) < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preço inválido");
            }
            anuncio.setPreco(body.preco());
        }
        if (body.cidade() != null) {
            anuncio.setCidade(normalizarCidadeAdmin(body.cidade()));
        }
        if (body.quantidade() != null) {
            if (body.quantidade() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantidade inválida");
            }
            anuncio.setQuantidade(body.quantidade());
        }
        if (body.categoriaAnimal() != null) {
            anuncio.setCategoriaAnimal(body.categoriaAnimal());
        }
        if (body.aptidao() != null) {
            anuncio.setAptidao(body.aptidao());
        }
        if (body.raca() != null) {
            anuncio.setRaca(body.raca());
        }
        if (body.tipoVenda() != null) {
            anuncio.setTipoVenda(body.tipoVenda());
        }
        return AdminAnuncioResponse.from(anuncios.save(anuncio));
    }

    private static String textoObrigatorio(String valor, String mensagem) {
        if (valor == null || valor.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, mensagem);
        }
        return valor.trim();
    }

    /** "Cidade - UF" ou o fallback "Local a combinar". */
    static String cidadeComUf(String cidade) {
        String normal = normalizarCidadeAdmin(cidade);
        if (CidadesGoias.SEM_CIDADE.equals(normal)) {
            return normal;
        }
        if (ufDe(normal) == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Use o formato Cidade - UF, por exemplo Formosa - GO");
        }
        return normal;
    }

    static String ufDe(String cidade) {
        if (cidade == null || CidadesGoias.SEM_CIDADE.equals(cidade)) {
            return null;
        }
        int separador = cidade.lastIndexOf(" - ");
        if (separador < 0 || separador + 5 != cidade.length()) {
            return null;
        }
        String uf = cidade.substring(separador + 3);
        if (uf.length() == 2 && uf.equals(uf.toUpperCase(Locale.ROOT)) && uf.chars().allMatch(Character::isLetter)) {
            return uf;
        }
        return null;
    }

    /** Arquivo tem prioridade sobre o link. Os dois vazios deixam o anúncio sem foto. */
    private String fotoDoPedido(String urlFoto, List<MultipartFile> imagens) {
        List<MultipartFile> arquivos = imagens == null
                ? List.of()
                : imagens.stream().filter(imagem -> imagem != null && !imagem.isEmpty()).toList();
        if (arquivos.size() > 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie no máximo 1 foto por anúncio.");
        }
        if (arquivos.isEmpty()) {
            return fotoOuNulo(urlFoto);
        }
        MultipartFile arquivo = arquivos.get(0);
        armazenamento.validar(arquivo);
        String salva = armazenamento.salvar(arquivo);
        apagarFotoSeFalhar(salva);
        return salva;
    }

    private void apagarFotoSeFalhar(String url) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    armazenamento.remover(url);
                }
            }
        });
    }

    static String fotoOuNulo(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String limpa = url.trim();
        if (limpa.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Link da foto muito longo");
        }
        if (!(limpa.startsWith("https://") || limpa.startsWith("http://") || limpa.startsWith("/uploads/"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um link de foto http(s)");
        }
        return limpa;
    }

    static String whatsappOuNulo(String whatsapp) {
        if (whatsapp == null || whatsapp.isBlank()) {
            return null;
        }
        String numero = PhoneUtils.normalizar(whatsapp);
        if (!PhoneUtils.celularBrasileiro(numero)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um WhatsApp com DDD");
        }
        return numero;
    }

    static String normalizarCidadeAdmin(String cidade) {
        if (cidade == null || cidade.isBlank()) {
            return CidadesGoias.SEM_CIDADE;
        }
        String limpa = cidade.trim();
        if (limpa.equalsIgnoreCase("SEM_CIDADE")
                || limpa.toLowerCase().startsWith("sem_cidade")
                || limpa.toLowerCase().startsWith("a confirmar")) {
            return CidadesGoias.SEM_CIDADE;
        }
        return limpa;
    }

    static void exigirAdmin(Usuario usuario) {
        if (usuario == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faça login");
        }
        if (!usuario.isAdmin()) {
            // 400: o app trata 403 de sessão e desloga.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sem permissão de administrador");
        }
    }
}
