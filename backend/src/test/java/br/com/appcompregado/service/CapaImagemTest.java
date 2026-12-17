package br.com.appcompregado.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.appcompregado.config.UploadProperties;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CapaImagemTest {

    @TempDir
    Path pasta;

    @Test
    void miniaturaCabeNoLadoDaVitrineEGuardaJpeg() throws Exception {
        BufferedImage origem = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        var g = origem.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 1280, 720);
        g.dispose();
        Path arquivo = pasta.resolve("lote.jpg");
        ImageIO.write(origem, "jpg", arquivo.toFile());

        byte[] capa = servico().bytesCapa("lote.jpg");

        BufferedImage lida = ImageIO.read(new java.io.ByteArrayInputStream(capa));
        assertThat(lida.getWidth()).isLessThanOrEqualTo(ArmazenamentoLocalService.LADO_CAPA);
        assertThat(lida.getHeight()).isLessThanOrEqualTo(ArmazenamentoLocalService.LADO_CAPA);
        assertThat(lida.getWidth()).isEqualTo(640);
        assertThat(Files.exists(pasta.resolve("lote-capa.jpg"))).isTrue();
        assertThat(capa.length).isLessThan((int) Files.size(arquivo));
    }

    @Test
    void nomeForaDaPastaNaoLeArquivo() {
        assertThatThrownBy(() -> servico().bytesCapa("../segredo.jpg"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    private ArmazenamentoLocalService servico() {
        UploadProperties props = new UploadProperties();
        props.setDir(pasta.toString());
        return new ArmazenamentoLocalService(props);
    }
}
