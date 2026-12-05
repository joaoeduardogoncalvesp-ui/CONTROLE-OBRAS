package br.ueg.sgo.service;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.Perfil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Backup completo do SGO: dados de todas as tabelas de negócio em JSON e os
 * anexos em pasta (RNF06). O pacote é baixado pelo navegador (botões Backup e
 * Exportar) e pode ser restaurado por upload (botão Importar), sempre restrito
 * ao perfil ADMIN.
 *
 * <p>A importação substitui todos os dados: apaga as tabelas na ordem inversa
 * das chaves estrangeiras e reinsere os registros com os mesmos identificadores,
 * em uma única transação. As sessões são encerradas para que todos entrem
 * novamente com os usuários restaurados.</p>
 */
@Service
public class BackupService {

    private static final Logger LOG = LoggerFactory.getLogger(BackupService.class);

    public static final String FORMATO = "sgo-backup";
    public static final int VERSAO = 1;

    static final String ARQUIVO_DADOS = "dados.json";
    static final String PASTA_ANEXOS = "anexos/";

    /** Ordem de inserção (respeita as chaves estrangeiras). */
    static final List<String> TABELAS = List.of(
            "obra",
            "usuario",
            "usuario_permissao",
            "usuario_obra",
            "funcionario",
            "fornecedor",
            "fornecedor_obra",
            "ferramenta",
            "ferramenta_obra",
            "categoria_despesa",
            "locacao_ferramenta",
            "pagamento",
            "diaria",
            "gasto",
            "pedido_orcamento",
            "pedido_item",
            "ordem_compra",
            "prestacao",
            "prestacao_lancamento",
            "anexo",
            "auditoria",
            "sequencia");

    /** Tabelas sem a coluna id (não têm sequência a reiniciar). */
    private static final Set<String> SEM_ID = Set.of("usuario_obra", "usuario_permissao",
            "fornecedor_obra", "sequencia");

    /** Ordem de exclusão (inversa das chaves estrangeiras). */
    private static final List<String> EXCLUSAO = List.of(
            "sessao",
            "anexo",
            "auditoria",
            "gasto",
            "diaria",
            "pagamento",
            "ordem_compra",
            "pedido_item",
            "pedido_orcamento",
            "prestacao_lancamento",
            "prestacao",
            "categoria_despesa",
            "locacao_ferramenta",
            "ferramenta_obra",
            "ferramenta",
            "fornecedor_obra",
            "fornecedor",
            "funcionario",
            "usuario_permissao",
            "usuario_obra",
            "usuario",
            "obra",
            "sequencia");

    private static final long LIMITE_DESCOMPACTADO = 512L * 1024L * 1024L;
    private static final int LIMITE_ENTRADAS = 20_000;

    public record Pacote(byte[] zip, Map<String, Integer> registros, int arquivos) {
    }

    public record ImportacaoResultado(Map<String, Integer> registros, int arquivos) {
    }

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final AcessoService acesso;
    private final AnexoService anexos;
    private final Map<String, Map<String, Integer>> tiposColunas = new ConcurrentHashMap<>();

    public BackupService(JdbcTemplate jdbc,
                         ObjectMapper json,
                         AcessoService acesso,
                         AnexoService anexos) {
        this.jdbc = jdbc;
        this.json = json;
        this.acesso = acesso;
        this.anexos = anexos;
    }

    /* ----------------------------------------------------------- exportar --- */

    @Transactional(readOnly = true)
    public Pacote exportarTudo(Sessao sessao) {
        acesso.exigirPerfil(sessao, Perfil.ADMIN);
        return montarPacote();
    }

    @Transactional(readOnly = true)
    public byte[] exportarDados(Sessao sessao) {
        acesso.exigirPerfil(sessao, Perfil.ADMIN);
        return escreverJson(montarDados().raiz());
    }

    private Pacote montarPacote() {
        Dados dados = montarDados();
        byte[] dadosJson = escreverJson(dados.raiz());
        List<java.nio.file.Path> arquivos = arquivosAnexos();
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(saida)) {
            zip.putNextEntry(new ZipEntry(ARQUIVO_DADOS));
            zip.write(dadosJson);
            zip.closeEntry();
            for (java.nio.file.Path arquivo : arquivos) {
                zip.putNextEntry(new ZipEntry(PASTA_ANEXOS + arquivo.getFileName()));
                java.nio.file.Files.copy(arquivo, zip);
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new RegraNegocioException("não foi possível gerar o arquivo de backup");
        }
        return new Pacote(saida.toByteArray(), dados.contagens(), arquivos.size());
    }

    private record Dados(ObjectNode raiz, Map<String, Integer> contagens) {
    }

    private Dados montarDados() {
        ObjectNode raiz = json.createObjectNode();
        raiz.put("formato", FORMATO);
        raiz.put("versao", VERSAO);
        raiz.put("geradoEm", LocalDateTime.now().toString());
        ObjectNode tabelas = raiz.putObject("tabelas");
        Map<String, Integer> contagens = new LinkedHashMap<>();

        for (String tabela : TABELAS) {
            List<Map<String, Object>> linhas = jdbc.queryForList("select * from " + tabela);
            ArrayNode array = tabelas.putArray(tabela);
            for (Map<String, Object> linha : linhas) {
                ObjectNode registro = array.addObject();
                linha.forEach((coluna, valor) -> {
                    if (valor == null) {
                        registro.putNull(coluna);
                    } else if (valor instanceof Timestamp dataHora) {
                        registro.put(coluna, dataHora.toLocalDateTime().toString());
                    } else if (valor instanceof java.sql.Date data) {
                        registro.put(coluna, data.toLocalDate().toString());
                    } else if (valor instanceof Boolean booleano) {
                        registro.put(coluna, booleano);
                    } else if (valor instanceof java.math.BigDecimal decimal) {
                        registro.put(coluna, decimal);
                    } else if (valor instanceof Number numero) {
                        registro.put(coluna, numero.longValue());
                    } else {
                        registro.put(coluna, valor.toString());
                    }
                });
                renomearAnexo(registro);
            }
            contagens.put(tabela, linhas.size());
        }
        return new Dados(raiz, contagens);
    }

    /**
     * No JSON exportado o caminho absoluto do anexo vira um caminho relativo
     * dentro do zip. Na importação ele é convertido de volta para a pasta
     * configurada nesta instalação.
     */
    private void renomearAnexo(ObjectNode registro) {
        for (String campo : List.of("anexo_caminho", "caminho")) {
            JsonNode valor = registro.get(campo);
            if (valor == null || valor.isNull() || valor.asText().isBlank()) {
                continue;
            }
            String nome = java.nio.file.Paths.get(valor.asText()).getFileName().toString();
            registro.put(campo, PASTA_ANEXOS + nome);
        }
    }

    private byte[] escreverJson(JsonNode raiz) {
        try {
            return json.writerWithDefaultPrettyPrinter().writeValueAsBytes(raiz);
        } catch (IOException e) {
            throw new RegraNegocioException("não foi possível gerar o JSON do backup");
        }
    }

    private List<java.nio.file.Path> arquivosAnexos() {
        try {
            java.nio.file.Files.createDirectories(anexos.pasta());
            try (Stream<java.nio.file.Path> lista = java.nio.file.Files.list(anexos.pasta())) {
                return lista.filter(java.nio.file.Files::isRegularFile).sorted().toList();
            }
        } catch (IOException e) {
            throw new RegraNegocioException("não foi possível ler a pasta de anexos");
        }
    }

    /* ----------------------------------------------------------- importar --- */

    @Transactional
    public ImportacaoResultado importar(Sessao sessao, MultipartFile arquivo) {
        acesso.exigirPerfil(sessao, Perfil.ADMIN);
        if (arquivo == null || arquivo.isEmpty()) {
            throw new RegraNegocioException("selecione o arquivo de backup");
        }
        byte[] conteudo;
        try {
            conteudo = arquivo.getBytes();
        } catch (IOException e) {
            throw new RegraNegocioException("não foi possível ler o arquivo enviado");
        }
        if (conteudo.length == 0) {
            throw new RegraNegocioException("o arquivo de backup está vazio");
        }

        JsonNode raiz;
        Map<String, byte[]> anexosZip = Map.of();
        if (pareceJson(conteudo)) {
            raiz = lerJson(conteudo);
        } else {
            LeituraZip leitura = lerZip(conteudo);
            raiz = leitura.raiz();
            anexosZip = leitura.arquivos();
        }

        ObjectNode tabelas = validar(raiz);
        Map<String, Integer> registros = substituirDados(tabelas);
        int arquivos = restaurarAnexos(anexosZip);
        LOG.info("backup importado: {} registros e {} anexos", registros, arquivos);
        return new ImportacaoResultado(registros, arquivos);
    }

    private boolean pareceJson(byte[] conteudo) {
        for (byte b : conteudo) {
            if (Character.isWhitespace(b)) {
                continue;
            }
            return b == '{';
        }
        return false;
    }

    private JsonNode lerJson(byte[] conteudo) {
        try {
            return json.readTree(conteudo);
        } catch (IOException e) {
            throw new RegraNegocioException("arquivo JSON inválido");
        }
    }

    private record LeituraZip(JsonNode raiz, Map<String, byte[]> arquivos) {
    }

    private LeituraZip lerZip(byte[] conteudo) {
        byte[] dados = null;
        Map<String, byte[]> arquivos = new LinkedHashMap<>();
        long total = 0;
        int entradas = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(conteudo))) {
            ZipEntry entrada;
            while ((entrada = zip.getNextEntry()) != null) {
                if (++entradas > LIMITE_ENTRADAS) {
                    throw new RegraNegocioException("arquivo de backup inválido: entradas demais");
                }
                if (entrada.isDirectory()) {
                    continue;
                }
                String nome = entrada.getName().replace('\\', '/');
                byte[] bytes = zip.readAllBytes();
                total += bytes.length;
                if (total > LIMITE_DESCOMPACTADO) {
                    throw new RegraNegocioException("arquivo de backup muito grande");
                }
                if (nome.equals(ARQUIVO_DADOS)) {
                    dados = bytes;
                } else if (nome.startsWith(PASTA_ANEXOS)) {
                    String base = nome.substring(PASTA_ANEXOS.length());
                    validarNomeAnexo(base);
                    arquivos.put(base, bytes);
                }
            }
        } catch (IOException e) {
            throw new RegraNegocioException("arquivo ZIP inválido");
        }
        if (dados == null) {
            throw new RegraNegocioException("o arquivo não contém " + ARQUIVO_DADOS);
        }
        return new LeituraZip(lerJson(dados), arquivos);
    }

    private void validarNomeAnexo(String nome) {
        if (nome.isBlank() || nome.contains("/") || nome.contains("\\") || nome.contains("..")) {
            throw new RegraNegocioException("arquivo de backup inválido: nome de anexo inválido");
        }
    }

    private int restaurarAnexos(Map<String, byte[]> arquivos) {
        int total = 0;
        try {
            java.nio.file.Files.createDirectories(anexos.pasta());
        } catch (IOException e) {
            throw new RegraNegocioException("não foi possível criar a pasta de anexos");
        }
        for (Map.Entry<String, byte[]> item : arquivos.entrySet()) {
            java.nio.file.Path destino = anexos.pasta().resolve(item.getKey()).normalize();
            if (!destino.startsWith(anexos.pasta()) || destino.getParent() == null
                    || !destino.getParent().equals(anexos.pasta())) {
                throw new RegraNegocioException("arquivo de backup inválido: caminho de anexo inválido");
            }
            try {
                java.nio.file.Files.copy(new ByteArrayInputStream(item.getValue()), destino,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                total++;
            } catch (IOException e) {
                throw new RegraNegocioException("não foi possível restaurar o anexo " + item.getKey());
            }
        }
        return total;
    }

    private ObjectNode validar(JsonNode raiz) {
        if (raiz == null || !raiz.isObject()) {
            throw new RegraNegocioException("arquivo de backup inválido");
        }
        if (!FORMATO.equals(raiz.path("formato").asText())) {
            throw new RegraNegocioException("arquivo não é um backup do SGO");
        }
        int versao = raiz.path("versao").asInt(0);
        if (versao < 1 || versao > VERSAO) {
            throw new RegraNegocioException("versão de backup não suportada: " + versao);
        }
        JsonNode tabelas = raiz.get("tabelas");
        if (tabelas == null || !tabelas.isObject()) {
            throw new RegraNegocioException("backup sem a seção de dados");
        }
        for (Iterator<String> nomes = tabelas.fieldNames(); nomes.hasNext(); ) {
            String tabela = nomes.next();
            if (!TABELAS.contains(tabela)) {
                throw new RegraNegocioException("tabela desconhecida no backup: " + tabela);
            }
            if (!tabelas.get(tabela).isArray()) {
                throw new RegraNegocioException("dados inválidos para a tabela " + tabela);
            }
        }
        return (ObjectNode) tabelas;
    }

    private Map<String, Integer> substituirDados(ObjectNode tabelas) {
        for (String tabela : EXCLUSAO) {
            jdbc.update("delete from " + tabela);
        }
        Map<String, Integer> contagens = new LinkedHashMap<>();
        for (String tabela : TABELAS) {
            JsonNode linhas = tabelas.get(tabela);
            contagens.put(tabela, linhas == null ? 0 : inserir(tabela, linhas));
        }
        reiniciarSequencias();
        return contagens;
    }

    private int inserir(String tabela, JsonNode linhas) {
        Map<String, Integer> tipos = tiposColunas(tabela);
        List<JsonNode> relacionamentos = new ArrayList<>();
        int total = 0;
        for (JsonNode linha : linhas) {
            List<String> colunas = new ArrayList<>();
            List<Object> valores = new ArrayList<>();
            linha.fields().forEachRemaining(campo -> {
                String coluna = campo.getKey().toLowerCase(Locale.ROOT);
                if (coluna.equals("locacao_anterior_id")) {
                    relacionamentos.add(linha);
                    return;
                }
                Integer tipo = tipos.get(coluna);
                if (tipo == null) {
                    return;
                }
                if (coluna.endsWith("anexo_caminho") || coluna.equals("caminho")) {
                    valores.add(caminhoAnexo(campo.getValue()));
                } else {
                    valores.add(converter(campo.getValue(), tipo));
                }
                colunas.add(coluna);
            });
            if (colunas.isEmpty()) {
                continue;
            }
            String sql = "insert into " + tabela + " (" + String.join(", ", colunas) + ") values ("
                    + String.join(", ", java.util.Collections.nCopies(colunas.size(), "?")) + ")";
            jdbc.update(sql, valores.toArray());
            total++;
        }
        for (JsonNode linha : relacionamentos) {
            JsonNode anterior = linha.get("locacao_anterior_id");
            if (anterior != null && !anterior.isNull()) {
                jdbc.update("update locacao_ferramenta set locacao_anterior_id = ? where id = ?",
                        anterior.asLong(), linha.get("id").asLong());
            }
        }
        return total;
    }

    private String caminhoAnexo(JsonNode valor) {
        if (valor == null || valor.isNull() || valor.asText().isBlank()) {
            return null;
        }
        String informado = valor.asText().replace('\\', '/');
        String nome = informado.substring(informado.lastIndexOf('/') + 1);
        validarNomeAnexo(nome);
        return anexos.pasta().resolve(nome).toString();
    }

    private Object converter(JsonNode valor, int tipo) {
        if (valor == null || valor.isNull()) {
            return null;
        }
        try {
            return switch (tipo) {
                case Types.DATE -> java.sql.Date.valueOf(valor.asText());
                case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE ->
                        Timestamp.valueOf(LocalDateTime.parse(valor.asText()));
                case Types.BIGINT -> valor.asLong();
                case Types.INTEGER, Types.SMALLINT, Types.TINYINT -> valor.asInt();
                case Types.NUMERIC, Types.DECIMAL -> valor.decimalValue();
                case Types.BOOLEAN, Types.BIT -> valor.asBoolean();
                default -> valor.asText();
            };
        } catch (RuntimeException e) {
            throw new RegraNegocioException("valor inválido no backup: " + valor.asText());
        }
    }

    private Map<String, Integer> tiposColunas(String tabela) {
        return tiposColunas.computeIfAbsent(tabela, nome -> {
            Map<String, Integer> tipos = new LinkedHashMap<>();
            jdbc.execute((ConnectionCallback<Void>) conexao -> {
                DatabaseMetaData meta = conexao.getMetaData();
                try (ResultSet colunas = meta.getColumns(null, null, nome, null)) {
                    while (colunas.next()) {
                        tipos.put(colunas.getString("COLUMN_NAME").toLowerCase(Locale.ROOT),
                                colunas.getInt("DATA_TYPE"));
                    }
                }
                return null;
            });
            if (tipos.isEmpty()) {
                throw new RegraNegocioException("tabela desconhecida no backup: " + nome);
            }
            return tipos;
        });
    }

    private void reiniciarSequencias() {
        for (String tabela : TABELAS) {
            if (SEM_ID.contains(tabela)) {
                continue;
            }
            Long maior = jdbc.queryForObject("select coalesce(max(id), 0) from " + tabela, Long.class);
            long proximo = (maior == null ? 0 : maior) + 1;
            jdbc.execute("alter table " + tabela + " alter column id restart with " + proximo);
        }
    }
}
