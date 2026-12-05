package br.ueg.sgo.service;

import br.ueg.sgo.exception.RegraNegocioException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Converte a primeira página de um PDF em PNG para pré-visualização e
 * incorporação nos relatórios.
 */
public final class PdfPreview {

    private PdfPreview() {
    }

    public static byte[] primeiraPaginaPng(Path pdf, int dpi) {
        try (PDDocument documento = PDDocument.load(pdf.toFile())) {
            if (documento.getNumberOfPages() == 0) {
                throw new RegraNegocioException("PDF sem páginas");
            }
            BufferedImage imagem = new PDFRenderer(documento).renderImageWithDPI(0, dpi);
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            ImageIO.write(imagem, "png", saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new RegraNegocioException("não foi possível converter o PDF em imagem");
        }
    }
}
