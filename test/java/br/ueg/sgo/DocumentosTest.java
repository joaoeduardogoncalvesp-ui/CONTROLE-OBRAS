package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.Prestacao;
import br.ueg.sgo.model.PedidoOrcamento;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.CategoriaDespesa;
import br.ueg.sgo.model.DestinatarioTipo;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.RecorrenciaLocacao;
import br.ueg.sgo.service.PedidoService;
import br.ueg.sgo.exception.RegraNegocioException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class DocumentosTest extends TesteBase {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private br.ueg.sgo.service.AnexoService anexoService;

    private static final byte[] PDF = "%PDF-1.4\n% teste\n".getBytes();

    private Cookie[] cookies;
    private String csrf;

    private void entrar(Usuario usuario) throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"%s"}
                                """.formatted(usuario.getEmail(), SENHA)))
                .andExpect(status().isOk())
                .andReturn();
        cookies = resultado.getResponse().getCookies();
        csrf = Arrays.stream(cookies)
                .filter(c -> c.getName().equals("SGO_CSRF"))
                .findFirst()
                .orElseThrow()
                .getValue();
    }

    private MockHttpServletRequestBuilder comSessao(MockHttpServletRequestBuilder construtor) {
        return construtor.cookie(cookies);
    }

    private MockHttpServletRequestBuilder alterando(MockHttpServletRequestBuilder construtor) {
        return construtor.cookie(cookies).header("X-CSRF-Token", csrf);
    }

    private Usuario usuarioComPerfil(Perfil perfil, Obra obra) {
        return usuario(perfil, obra);
    }

    private OrdemCompra ordemDeCompra(Usuario usuario, Obra obra, Fornecedor fornecedor) {
        return ordemService.criarOrdem(sessao(usuario), obra.getId(), null, fornecedor.getId(),
                new BigDecimal("500.00"), null, null);
    }

    @Test
    @DisplayName("CT-IMP-72 - upload de PDF é aceito e pode ser baixado")
    void uploadEDownloadDePdf() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuarioComPerfil(Perfil.ALMOXARIFADO, obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemDeCompra(almox, obra, fornecedor);
        entrar(almox);

        mockMvc.perform(alterando(multipart("/api/ordens/{id}/anexo", ordem.getId())
                        .file(new MockMultipartFile("arquivo", "orcamento.pdf", "application/pdf", PDF))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anexoTipo").value("application/pdf"));

        mockMvc.perform(comSessao(get("/api/ordens/{id}/anexo", ordem.getId())))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes(PDF));
    }

    private byte[] pdfValido() throws Exception {
        var saida = new java.io.ByteArrayOutputStream();
        var documento = new com.lowagie.text.Document();
        com.lowagie.text.pdf.PdfWriter.getInstance(documento, saida);
        documento.open();
        documento.add(new com.lowagie.text.Paragraph("Anexo de teste"));
        documento.close();
        return saida.toByteArray();
    }

    @Test
    @DisplayName("CT-IMP-92 - PDF anexado gera pré-visualização em imagem")
    void previewPdf() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuarioComPerfil(Perfil.ALMOXARIFADO, obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemDeCompra(almox, obra, fornecedor);
        entrar(almox);

        mockMvc.perform(alterando(multipart("/api/ordens/{id}/anexo", ordem.getId())
                        .file(new MockMultipartFile("arquivo", "orcamento.pdf",
                                "application/pdf", pdfValido()))))
                .andExpect(status().isOk());

        byte[] preview = mockMvc.perform(comSessao(
                        get("/api/ordens/{id}/anexo/preview", ordem.getId())))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(preview).hasSizeGreaterThan(100);
        assertThat(preview[0]).isEqualTo((byte) 0x89);
        assertThat(new String(preview, 1, 3, java.nio.charset.StandardCharsets.US_ASCII))
                .isEqualTo("PNG");
    }

    @Test
    @DisplayName("CT-IMP-76 - anexo sem content-type usa a extensão do arquivo")
    void anexoSemContentType() {
        var salvo = anexoService.salvar(
                new MockMultipartFile("arquivo", "foto.jpg", null, "conteudo".getBytes()));
        assertThat(salvo.tipo()).isEqualTo("image/jpeg");
    }

    @Test
    @DisplayName("CT-IMP-73 - formato não permitido é recusado (D02)")
    void formatoInvalido() {
        assertThatThrownBy(() -> anexoService.salvar(
                new MockMultipartFile("arquivo", "arquivo.txt", "text/plain", "texto".getBytes())))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("jpg, png ou pdf");
    }

    @Test
    @DisplayName("CT-IMP-74 - anexo acima de 5 MB é recusado")
    void anexoGrande() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuarioComPerfil(Perfil.ALMOXARIFADO, obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemDeCompra(almox, obra, fornecedor);
        entrar(almox);
        byte[] grande = new byte[5 * 1024 * 1024 + 10];

        mockMvc.perform(alterando(multipart("/api/ordens/{id}/anexo", ordem.getId())
                        .file(new MockMultipartFile("arquivo", "grande.pdf", "application/pdf", grande))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("o anexo deve ter no máximo 5 MB"));
    }

    @Test
    @DisplayName("CT-IMP-75 - texto do pedido traz número, itens e obra")
    void textoDoPedido() {
        Obra obra = obra("Obra A");
        Usuario almox = usuarioComPerfil(Perfil.ALMOXARIFADO, obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = pedidoService.criarPedido(sessao(almox), obra.getId(),
                DestinatarioTipo.FORNECEDOR, fornecedor.getId(), null, null,
                List.of(new PedidoService.ItemPedido("Cimento", new BigDecimal("10"), "SC", null)));

        String texto = pedidoService.textoPedido(pedido);

        assertThat(texto).contains(pedido.getNumero());
        assertThat(texto).contains("Cimento");
        assertThat(texto).contains("Obra A");
        assertThat(texto).contains("10 SC Cimento");
    }

    @Test
    @DisplayName("CT109 - texto do pedido pode ser copiado sem depender de telefone")
    void textoParaCopiar() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuarioComPerfil(Perfil.ALMOXARIFADO, obra);
        PedidoOrcamento pedido = pedidoService.criarPedido(sessao(almox), obra.getId(),
                DestinatarioTipo.AVULSO, null, "Destinatário avulso", "sem telefone",
                List.of(new PedidoService.ItemPedido("Cimento", new BigDecimal("10"), "SC", null)));
        entrar(almox);

        mockMvc.perform(comSessao(get("/api/pedidos/{id}/texto", pedido.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.texto").value(org.hamcrest.Matchers.containsString("Cimento")));
        mockMvc.perform(comSessao(get("/api/pedidos/{id}/whatsapp", pedido.getId())))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("CT110 - anexo do lançamento da prestação pode ser baixado")
    void anexoLancamentoPrestacao() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuarioComPerfil(Perfil.GESTOR, obra);
        Sessao sessao = sessao(gestor);
        Prestacao prestacao = prestacaoService.abrir(sessao, obra.getId(), "Prestação de agosto",
                LocalDate.now(), new BigDecimal("1000.00"));
        prestacaoService.lancar(sessao, prestacao.getId(), "Material", LocalDate.now().minusDays(1),
                new BigDecimal("350.00"), CategoriaDespesa.MATERIAL, null, null);
        entrar(gestor);

        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G'};
        mockMvc.perform(alterando(multipart(
                        "/api/prestacoes/{id}/lancamentos/{numero}/anexo",
                        prestacao.getId(), 1)
                        .file(new MockMultipartFile("arquivo", "cupom.png", "image/png", png))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anexoTipo").value("image/png"));

        mockMvc.perform(comSessao(get(
                        "/api/prestacoes/{id}/lancamentos/{numero}/anexo",
                        prestacao.getId(), 1)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(png));
    }

    @Test
    @DisplayName("CT111 - rótulo do saldo fica restrito ao PDF, fora do JSON")
    void rotuloSaldoForaDoJson() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuarioComPerfil(Perfil.GESTOR, obra);
        Sessao sessao = sessao(gestor);
        Prestacao prestacao = prestacaoService.abrir(sessao, obra.getId(), "Prestação de setembro",
                LocalDate.now(), new BigDecimal("1000.00"));
        entrar(gestor);

        mockMvc.perform(comSessao(get("/api/prestacoes/{id}/resumo", prestacao.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saldo").value(1000.00))
                .andExpect(jsonPath("$.rotuloSaldo").doesNotExist());
    }

    @Test
    @DisplayName("CT-IMP-76 - PDF da ordem de compra é gerado")
    void pdfOrdem() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuarioComPerfil(Perfil.ALMOXARIFADO, obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemDeCompra(almox, obra, fornecedor);
        entrar(almox);

        byte[] pdf = mockMvc.perform(comSessao(get("/api/ordens/{id}/pdf", ordem.getId())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Solicitação de Pagamento");
        assertThat(texto).contains("Data de criação:");
    }

    @Test
    @DisplayName("CT-IMP-98 - PDF de diárias abertas é gerado com os dados de pagamento")
    void pdfDiariasAbertas() throws Exception {
        Obra obra = obra("Obra A");
        var funcionario = funcionario(obra);
        Usuario admin = usuarioComPerfil(Perfil.ADMIN, obra);
        diariaService.lancar(sessao(admin), funcionario.getId(), LocalDate.now().minusDays(1),
                null, BigDecimal.ZERO, null);
        entrar(admin);

        byte[] pdf = mockMvc.perform(comSessao(get("/api/diarias/abertas/pdf")
                        .param("obraId", obra.getId().toString())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Pagamento Diárias");
        assertThat(texto).contains("Data de criação:");
        assertThat(texto).contains("Obra A");
    }

    @Test
    @DisplayName("CT-IMP-105 - PDF de ferramentas da obra é gerado")
    void pdfFerramentas() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuarioComPerfil(Perfil.ALMOXARIFADO, obra);
        var ferramenta = ferramentaService.cadastrar(sessao(almox), "Furadeira", "UN", null);
        ferramentaService.ajustar(sessao(almox), ferramenta.getId(), obra.getId(), 3);
        entrar(almox);

        byte[] pdf = mockMvc.perform(comSessao(
                        get("/api/obras/{id}/ferramentas/pdf", obra.getId())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(pdf).hasSizeGreaterThan(500);
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
    }

    @Test
    @DisplayName("CT-IMP-120 - PDF de locações de ferramentas é gerado")
    void pdfLocacoes() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuarioComPerfil(Perfil.GESTOR, obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        locacaoFerramentaService.criar(sessao(gestor), obra.getId(), fornecedor.getId(),
                "Betoneira 400 L", new BigDecimal("1.00"), "UN", new BigDecimal("250.00"),
                RecorrenciaLocacao.MENSAL, LocalDate.now(), LocalDate.now().plusDays(30));
        entrar(gestor);

        byte[] pdf = mockMvc.perform(comSessao(
                        get("/api/obras/{id}/locacoes/pdf", obra.getId())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(pdf).hasSizeGreaterThan(500);
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
    }

    @Test
    @DisplayName("CT-IMP-137 - PDF de ferramentas traz a data de criação no cabeçalho")
    void pdfFerramentasComDataDeCriacao() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuarioComPerfil(Perfil.ALMOXARIFADO, obra);
        var ferramenta = ferramentaService.cadastrar(sessao(almox), "Furadeira", "UN", null);
        ferramentaService.ajustar(sessao(almox), ferramenta.getId(), obra.getId(), 3);
        jdbc.update("update ferramenta_obra set criado_em = timestamp '2026-03-04 09:15:00'");
        entrar(almox);

        byte[] pdf = mockMvc.perform(comSessao(
                        get("/api/obras/{id}/ferramentas/pdf", obra.getId())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Data de criação: 04/03/2026 às 09:15");
        assertThat(texto).contains("Obra A");
        assertThat(texto).contains("Furadeira");
    }

    @Test
    @DisplayName("CT-IMP-138 - PDF de locações traz a data de criação no cabeçalho")
    void pdfLocacoesComDataDeCriacao() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuarioComPerfil(Perfil.GESTOR, obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        var locacao = locacaoFerramentaService.criar(sessao(gestor), obra.getId(),
                fornecedor.getId(), "Betoneira 400 L", new BigDecimal("1.00"), "UN",
                new BigDecimal("250.00"), RecorrenciaLocacao.MENSAL,
                LocalDate.now(), LocalDate.now().plusDays(30));
        assertThat(locacao.criadoEm()).isNotBlank();
        jdbc.update("update locacao_ferramenta set criado_em = timestamp '2026-05-06 14:20:00'");
        entrar(gestor);

        byte[] pdf = mockMvc.perform(comSessao(
                        get("/api/obras/{id}/locacoes/pdf", obra.getId())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Data de criação: 06/05/2026 às 14:20");
        assertThat(texto).contains("Obra A");
        assertThat(texto).contains("Betoneira 400 L");
    }

    private String textoDoPdf(byte[] pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument documento =
                     org.apache.pdfbox.pdmodel.PDDocument.load(pdf)) {
            return new org.apache.pdfbox.text.PDFTextStripper().getText(documento);
        }
    }

    @Test
    @DisplayName("CT-IMP-139 - PDF de gastos lista os lançamentos e o total")
    void pdfGastos() throws Exception {
        Obra obra = obra("Obra A");
        Usuario financeiro = usuarioComPerfil(Perfil.FINANCEIRO, obra);
        Funcionario funcionario = funcionario(obra);
        diariaService.lancar(sessao(usuarioComPerfil(Perfil.GESTOR, obra)), funcionario.getId(),
                LocalDate.now().minusDays(1), null, null, "diária teste");
        Pagamento pagamento = diariaService.fechar(sessao(financeiro), funcionario.getId(),
                LocalDate.now().minusDays(1), LocalDate.now().minusDays(1));
        pagamentoService.pagar(sessao(financeiro), pagamento.getId());
        entrar(financeiro);

        byte[] pdf = mockMvc.perform(comSessao(get("/api/gastos/pdf")
                        .param("obraId", obra.getId().toString())
                        .param("categoria", "DIARIA")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Relatório de Gastos");
        assertThat(texto).contains("Data de criação:");
        assertThat(texto).contains("Obra A");
        assertThat(texto).contains("Diária");
        assertThat(texto).contains("Total no período: R$ 150,00");
    }

    @Test
    @DisplayName("CT-IMP-148 - PDF de fornecedores lista os fornecedores cadastrados")
    void pdfFornecedores() throws Exception {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        fornecedor.getObras().add(obra);
        fornecedores.save(fornecedor);
        jdbc.update("update fornecedor set criado_em = timestamp '2026-02-03 10:45:00'");
        entrar(admin);

        byte[] pdf = mockMvc.perform(comSessao(get("/api/fornecedores/pdf")
                        .param("todos", "true")
                        .param("obraId", obra.getId().toString())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Relatório de Fornecedores");
        assertThat(texto).contains("Data de criação: 03/02/2026 às 10:45");
        assertThat(texto).contains("Locadora Central");
        assertThat(texto).contains("11.222.333/0001-81");
        assertThat(texto).contains("Obra A");
    }

    @Test
    @DisplayName("CT-IMP-149 - PDF de funcionários lista os funcionários cadastrados")
    void pdfFuncionarios() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuarioComPerfil(Perfil.GESTOR, obra);
        funcionario(obra);
        jdbc.update("update funcionario set criado_em = timestamp '2026-04-05 16:10:00'");
        entrar(gestor);

        byte[] pdf = mockMvc.perform(comSessao(get("/api/funcionarios/pdf")
                        .param("obraId", obra.getId().toString())
                        .param("ativos", "false")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Relatório de Funcionários");
        assertThat(texto).contains("Data de criação: 05/04/2026 às 16:10");
        assertThat(texto).contains("Funcionário Obra A");
        assertThat(texto).contains("529.982.247-25");
        assertThat(texto).contains("R$ 150,00");
    }

    @Test
    @DisplayName("CT-IMP-150 - PDF de usuários lista os usuários cadastrados")
    void pdfUsuarios() throws Exception {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        usuarioComPermissoes("conferente@sgo.test",
                java.util.EnumSet.of(br.ueg.sgo.model.Permissao.GASTOS), obra);
        jdbc.update("update usuario set criado_em = timestamp '2025-12-01 09:00:00'");
        jdbc.update("update usuario set criado_em = timestamp '2026-01-15 11:25:00'"
                + " where email = 'admin@sgo.test'");
        entrar(admin);

        byte[] pdf = mockMvc.perform(comSessao(get("/api/usuarios/pdf")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Relatório de Usuários");
        assertThat(texto).contains("Data de criação: 15/01/2026 às 11:25");
        assertThat(texto).contains("conferente@sgo.test");        assertThat(texto).contains("Gastos");
        assertThat(texto).contains("Acesso total");
    }

    @Test
    @DisplayName("CT-IMP-151 - PDF de pagamentos realizados traz o favorecido e a data de criação")
    void pdfPagamentos() throws Exception {
        Obra obra = obra("Obra A");
        Usuario financeiro = usuarioComPerfil(Perfil.FINANCEIRO, obra);
        Funcionario funcionario = funcionario(obra);
        diariaService.lancar(sessao(usuarioComPerfil(Perfil.GESTOR, obra)), funcionario.getId(),
                LocalDate.now().minusDays(1), null, null, "diária teste");
        Pagamento pagamento = diariaService.fechar(sessao(financeiro), funcionario.getId(),
                LocalDate.now().minusDays(1), LocalDate.now().minusDays(1));
        pagamentoService.pagar(sessao(financeiro), pagamento.getId());
        jdbc.update("update pagamento set criado_em = timestamp '2026-06-07 08:30:00'");
        entrar(financeiro);

        byte[] pdf = mockMvc.perform(comSessao(get("/api/pagamentos/pdf")
                        .param("obraId", obra.getId().toString())
                        .param("status", "PAGO")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        String texto = textoDoPdf(pdf);
        assertThat(texto).contains("Pagamentos Realizados");
        assertThat(texto).contains("Data de criação: 07/06/2026 às 08:30");
        assertThat(texto).contains("Obra A");
        assertThat(texto).contains("Funcionário Obra A");
        assertThat(texto).contains("Total pago: R$ 150,00");
        assertThat(texto).doesNotContain("Chave PIX");
        assertThat(texto).doesNotContain(funcionario.getChavePix());
    }

    @Test
    @DisplayName("CT-IMP-152 - cabeçalho dos PDFs não repete o nome da obra")
    void cabecalhoNaoRepeteObra() throws Exception {
        Obra obra = obra("Obra Cabecalho");
        Usuario admin = usuarioComPerfil(Perfil.ADMIN, obra);
        Funcionario funcionario = funcionario(obra);
        var ferramenta = ferramentaService.cadastrar(sessao(admin), "Serra", "UN", null);
        ferramentaService.ajustar(sessao(admin), ferramenta.getId(), obra.getId(), 1);
        Fornecedor fornecedor = fornecedor("Locadora Cabecalho", "11222333000181");
        locacaoFerramentaService.criar(sessao(admin), obra.getId(), fornecedor.getId(),
                "Andaime", new BigDecimal("1.00"), "UN", new BigDecimal("100.00"),
                RecorrenciaLocacao.MENSAL, LocalDate.now(), LocalDate.now().plusDays(10));
        diariaService.lancar(sessao(admin), funcionario.getId(), LocalDate.now().minusDays(1),
                null, BigDecimal.ZERO, null);
        entrar(admin);

        List<String> caminhos = List.of(
                "/api/obras/" + obra.getId() + "/ferramentas/pdf",
                "/api/obras/" + obra.getId() + "/locacoes/pdf",
                "/api/diarias/abertas/pdf?obraId=" + obra.getId(),
                "/api/diarias/pdf?obraId=" + obra.getId()
                        + "&inicio=" + LocalDate.now().minusDays(5)
                        + "&fim=" + LocalDate.now(),
                "/api/funcionarios/" + funcionario.getId() + "/diarias/pdf?inicio="
                        + LocalDate.now().minusDays(5) + "&fim=" + LocalDate.now(),
                "/api/usuarios/pdf",
                "/api/gastos/pdf?obraId=" + obra.getId(),
                "/api/pagamentos/pdf?obraId=" + obra.getId(),
                "/api/fornecedores/pdf?todos=true&obraId=" + obra.getId());

        for (String url : caminhos) {
            byte[] pdf = mockMvc.perform(comSessao(get(url)))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsByteArray();
            String cabecalho = textoDoPdf(pdf).lines()
                    .limit(6)
                    .reduce("", (a, b) -> a + " " + b);
            long ocorrencias = cabecalho.split("Obra Cabecalho", -1).length - 1;
            assertThat(ocorrencias)
                    .as("obra duplicada no cabeçalho de " + url)
                    .isLessThanOrEqualTo(1);
        }
    }

    @Test
    @DisplayName("CT-IMP-77 - PDF da prestação de contas é gerado com o saldo")
    void pdfPrestacao() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuarioComPerfil(Perfil.GESTOR, obra);
        Sessao sessao = sessao(gestor);
        Prestacao prestacao = prestacaoService.abrir(sessao, obra.getId(), "Prestação de julho",
                LocalDate.now(), new BigDecimal("1000.00"));
        prestacaoService.lancar(sessao, prestacao.getId(), "Material", LocalDate.now().minusDays(1),
                new BigDecimal("350.00"), CategoriaDespesa.MATERIAL, null, null);
        entrar(gestor);

        byte[] pdf = mockMvc.perform(comSessao(get("/api/prestacoes/{id}/pdf", prestacao.getId())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(pdf).hasSizeGreaterThan(500);
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
    }
}
