package br.com.appcompregado.service;

import br.com.appcompregado.config.UploadProperties;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Service
public class ArmazenamentoLocalService {

    public static final String CAMINHO_PUBLICO = "/uploads/";
    /** Lado maior da miniatura da vitrine. O detalhe continua com o arquivo original. */
    public static final int LADO_CAPA = 640;

    private static final Logger log = LoggerFactory.getLogger(ArmazenamentoLocalService.class);
    private static final String NOME_ARQUIVO = "[A-Za-z0-9][A-Za-z0-9._-]{0,120}";

    // A extensão vem desta lista, nunca do nome enviado, para o arquivo não ser servido como outro tipo.
    private static final Map<String, String> EXTENSOES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp",
            "image/gif", "gif");

    private final Path pasta;

    public ArmazenamentoLocalService(UploadProperties properties) {
        this.pasta = Paths.get(properties.getDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(pasta);
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível criar a pasta de uploads: " + pasta, e);
        }
    }

    public Path getPasta() {
        return pasta;
    }

    public void validar(MultipartFile imagem) {
        extensaoDe(imagem);
    }

    public String salvar(MultipartFile imagem) {
        String nome = UUID.randomUUID() + "." + extensaoDe(imagem);
        try (InputStream entrada = imagem.getInputStream()) {
            Files.copy(entrada, pasta.resolve(nome));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Falha ao salvar a foto.", e);
        }
        aquecerCapa(nome);

        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(CAMINHO_PUBLICO)
                .path(nome)
                .toUriString();
    }

    /** Foto chegando em base64 pelo webhook, sem MultipartFile. */
    public String salvarBytes(byte[] conteudo, String contentType) {
        if (conteudo == null || conteudo.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Foto vazia.");
        }
        String extensao = EXTENSOES.getOrDefault(contentType == null ? "" : contentType, "jpg");
        String nome = UUID.randomUUID() + "." + extensao;
        try {
            Files.write(pasta.resolve(nome), conteudo);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Falha ao salvar a foto.", e);
        }
        aquecerCapa(nome);
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(CAMINHO_PUBLICO)
                .path(nome)
                .toUriString();
    }

    /**
     * JPEG leve para o card. Gera e guarda ao lado do original na primeira leitura
     * das fotos que já estavam no disco.
     */
    public byte[] bytesCapa(String nome) {
        Path original = arquivoPublico(nome);
        if (!Files.isRegularFile(original)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Foto não encontrada.");
        }
        Path cache = arquivoPublico(nomeCapa(nome));
        try {
            if (Files.isRegularFile(cache)
                    && Files.getLastModifiedTime(cache).compareTo(Files.getLastModifiedTime(original)) >= 0) {
                return Files.readAllBytes(cache);
            }
            byte[] jpeg = reduzir(original);
            Path temporario = pasta.resolve(cache.getFileName().toString() + ".tmp");
            Files.write(temporario, jpeg);
            try {
                Files.move(temporario, cache, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException move) {
                Files.move(temporario, cache, StandardCopyOption.REPLACE_EXISTING);
            }
            return jpeg;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Foto não encontrada.");
        }
    }

    private static String extensaoDe(MultipartFile imagem) {
        if (imagem == null || imagem.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie uma foto do animal.");
        }
        String extensao = EXTENSOES.get(imagem.getContentType());
        if (extensao == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Use fotos JPG, PNG, WEBP ou GIF.");
        }
        return extensao;
    }

    public void remover(String url) {
        if (url == null) {
            return;
        }
        String nome = url.substring(url.lastIndexOf('/') + 1);
        Path arquivo = pasta.resolve(nome).normalize();
        if (nome.isBlank() || arquivo.equals(pasta) || !arquivo.startsWith(pasta)) {
            return;
        }
        try {
            Files.deleteIfExists(arquivo);
            Files.deleteIfExists(pasta.resolve(nomeCapa(nome)).normalize());
        } catch (IOException ignored) {
            // Arquivo órfão não impede a resposta de erro original.
        }
    }

    private void aquecerCapa(String nome) {
        try {
            bytesCapa(nome);
        } catch (RuntimeException e) {
            log.warn("Miniatura não gerada para {}: {}", nome, e.getMessage());
        }
    }

    private Path arquivoPublico(String nome) {
        if (nome == null || !nome.matches(NOME_ARQUIVO)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Foto não encontrada.");
        }
        Path arquivo = pasta.resolve(nome).normalize();
        if (!arquivo.startsWith(pasta)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Foto não encontrada.");
        }
        return arquivo;
    }

    static String nomeCapa(String nome) {
        int ponto = nome.lastIndexOf('.');
        String base = ponto > 0 ? nome.substring(0, ponto) : nome;
        return base + "-capa.jpg";
    }

    private static byte[] reduzir(Path original) throws IOException {
        BufferedImage origem = ImageIO.read(original.toFile());
        if (origem == null) {
            throw new IOException("formato sem miniatura");
        }
        int largura = origem.getWidth();
        int altura = origem.getHeight();
        double escala = Math.min(1d, LADO_CAPA / (double) Math.max(largura, altura));
        int novaLargura = Math.max(1, (int) Math.round(largura * escala));
        int novaAltura = Math.max(1, (int) Math.round(altura * escala));
        BufferedImage destino = new BufferedImage(novaLargura, novaAltura, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = destino.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(new Color(0x12, 0x12, 0x12));
        g.fillRect(0, 0, novaLargura, novaAltura);
        g.drawImage(origem, 0, 0, novaLargura, novaAltura, null);
        g.dispose();

        Iterator<ImageWriter> escritores = ImageIO.getImageWritersByFormatName("jpg");
        if (!escritores.hasNext()) {
            throw new IOException("sem gravador jpeg");
        }
        ImageWriter escritor = escritores.next();
        ImageWriteParam param = escritor.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(0.72f);
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        escritor.setOutput(new MemoryCacheImageOutputStream(saida));
        escritor.write(null, new IIOImage(destino, null, null), param);
        escritor.dispose();
        return saida.toByteArray();
    }
}
