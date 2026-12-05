package br.ueg.sgo.service;

import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Guarda anexos fora do banco (RNF06). O banco registra apenas o caminho.
 * Aceita jpg, png e pdf de até 5 MB (D02).
 */
@Service
public class AnexoService {

    private static final Logger LOG = LoggerFactory.getLogger(AnexoService.class);

    public record ArquivoSalvo(String caminho, String tipo, long tamanho) {
    }

    private static final Set<String> TIPOS_PERMITIDOS =
            Set.of("image/jpeg", "image/png", "application/pdf");
    private static final Set<String> EXTENSOES_PERMITIDAS =
            Set.of(".jpg", ".jpeg", ".png", ".pdf");
    private static final java.util.Map<String, String> TIPO_POR_EXTENSAO = java.util.Map.of(
            ".jpg", "image/jpeg",
            ".jpeg", "image/jpeg",
            ".png", "image/png",
            ".pdf", "application/pdf");

    private final Path pasta;
    private final Path pastaTemporariaAntiga;
    private final long limiteBytes;

    public AnexoService(@Value("${sgo.anexos.pasta}") String pasta,
                        @Value("${sgo.anexos.tamanho-maximo-mb:5}") int tamanhoMaximoMb) {
        this.pasta = Paths.get(pasta).toAbsolutePath().normalize();
        this.pastaTemporariaAntiga = Paths.get(
                System.getProperty("java.io.tmpdir"), "sgo-anexos").toAbsolutePath().normalize();
        this.limiteBytes = tamanhoMaximoMb * 1024L * 1024L;
        try {
            Files.createDirectories(this.pasta);
        } catch (IOException e) {
            throw new IllegalStateException("não foi possível criar a pasta de anexos", e);
        }
        migrarAnexosDaPastaTemporaria();
    }

    private void migrarAnexosDaPastaTemporaria() {
        if (pasta.equals(pastaTemporariaAntiga) || !Files.isDirectory(pastaTemporariaAntiga)) {
            return;
        }
        try (Stream<Path> arquivos = Files.list(pastaTemporariaAntiga)) {
            arquivos.filter(Files::isRegularFile).forEach(origem -> {
                Path destino = pasta.resolve(origem.getFileName().toString()).normalize();
                if (!destino.startsWith(pasta) || Files.exists(destino)) {
                    return;
                }
                try {
                    Files.copy(origem, destino, StandardCopyOption.COPY_ATTRIBUTES);
                } catch (IOException e) {
                    LOG.warn("não foi possível migrar o anexo {}", origem, e);
                }
            });
        } catch (IOException e) {
            LOG.warn("não foi possível ler a pasta temporária de anexos {}", pastaTemporariaAntiga, e);
        }
    }

    public ArquivoSalvo salvar(MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new RegraNegocioException("selecione um arquivo");
        }
        if (arquivo.getSize() > limiteBytes) {
            throw new RegraNegocioException("o anexo deve ter no máximo 5 MB");
        }
        String original = arquivo.getOriginalFilename() == null ? "" : arquivo.getOriginalFilename();
        String extensao = original.contains(".")
                ? original.substring(original.lastIndexOf('.')).toLowerCase(Locale.ROOT)
                : "";
        if (!EXTENSOES_PERMITIDAS.contains(extensao)) {
            throw new RegraNegocioException("formato inválido: use jpg, png ou pdf");
        }
        String tipoEsperado = TIPO_POR_EXTENSAO.get(extensao);
        String tipo = arquivo.getContentType() == null ? "" : arquivo.getContentType().toLowerCase(Locale.ROOT);
        if (tipo.isBlank() || tipo.equals("application/octet-stream")) {
            tipo = tipoEsperado;
        }
        if (tipo.equals("image/jpg") || tipo.equals("image/pjpeg")) {
            tipo = "image/jpeg";
        }
        if (!TIPOS_PERMITIDOS.contains(tipo) || !tipo.equals(tipoEsperado)) {
            throw new RegraNegocioException("formato inválido: use jpg, png ou pdf");
        }
        if (extensao.equals(".jpeg")) {
            extensao = ".jpg";
        }

        String nome = UUID.randomUUID() + extensao;
        try {
            Path destino = pasta.resolve(nome).normalize();
            if (!destino.startsWith(pasta)) {
                throw new RegraNegocioException("nome de arquivo inválido");
            }
            Files.copy(arquivo.getInputStream(), destino, StandardCopyOption.REPLACE_EXISTING);
            return new ArquivoSalvo(destino.toString(), tipo, arquivo.getSize());
        } catch (IOException e) {
            throw new RegraNegocioException("falha ao salvar o anexo");
        }
    }

    /** Pasta onde os anexos são gravados (usada pelo backup/restauração). */
    public Path pasta() {
        return pasta;
    }

    public Resource carregar(String caminho) {
        return new FileSystemResource(resolver(caminho));
    }

    /**
     * Resolve o caminho gravado no banco, aceitando também anexos antigos que
     * ficaram na pasta temporária ou que já foram migrados para a pasta atual.
     */
    public Path resolver(String caminho) {
        if (caminho == null || caminho.isBlank() || caminho.contains("..")) {
            throw new NaoEncontradoException("anexo não encontrado");
        }
        Path arquivo = Paths.get(caminho).toAbsolutePath().normalize();
        if ((arquivo.startsWith(pasta) || arquivo.startsWith(pastaTemporariaAntiga))
                && Files.exists(arquivo)) {
            return arquivo;
        }
        Path nome = arquivo.getFileName();
        if (nome != null) {
            Path naPastaAtual = pasta.resolve(nome.toString()).normalize();
            if (naPastaAtual.startsWith(pasta) && Files.exists(naPastaAtual)) {
                return naPastaAtual;
            }
        }
        throw new NaoEncontradoException("anexo não encontrado");
    }
}
