package br.ueg.sgo.service;

import br.ueg.sgo.model.CategoriaDespesa;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.Diaria;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.OrigemGasto;
import br.ueg.sgo.model.PedidoItem;
import br.ueg.sgo.model.PedidoOrcamento;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.Prestacao;
import br.ueg.sgo.model.PrestacaoLancamento;
import br.ueg.sgo.model.RecorrenciaLocacao;
import br.ueg.sgo.model.StatusLocacao;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.model.TipoDocumento;
import br.ueg.sgo.model.TipoPagamento;
import br.ueg.sgo.repository.ObraRepository;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Relatórios em PDF (RF44/RF45). Todos os documentos seguem o mesmo modelo
 * visual: título centralizado, identificação, dados em tabela de rótulo/valor,
 * seções e rodapé com a data/hora de geração.
 */
@Service
public class RelatorioService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");
    private static final DecimalFormat MOEDA;

    private static final Color CINZA_TEXTO = new Color(0.42f, 0.42f, 0.42f);
    private static final Color CINZA_LINHA = new Color(0.82f, 0.82f, 0.82f);
    private static final Color CINZA_LINHA_ESCURA = new Color(0.62f, 0.62f, 0.62f);

    private static final Font FONTE_TITULO =
            FontFactory.getFont(FontFactory.HELVETICA, 20, Font.NORMAL, Color.BLACK);
    private static final Font FONTE_SUBTITULO =
            FontFactory.getFont(FontFactory.HELVETICA, 9, Font.NORMAL, CINZA_TEXTO);
    private static final Font FONTE_GERADO =
            FontFactory.getFont(FontFactory.HELVETICA, 8, Font.NORMAL, CINZA_TEXTO);
    private static final Font FONTE_SECAO =
            FontFactory.getFont(FontFactory.HELVETICA, 11, Font.BOLD, Color.BLACK);
    private static final Font FONTE_ROTULO =
            FontFactory.getFont(FontFactory.HELVETICA, 9, Font.NORMAL, CINZA_TEXTO);
    private static final Font FONTE_VALOR =
            FontFactory.getFont(FontFactory.HELVETICA, 9, Font.BOLD, Color.BLACK);
    private static final Font FONTE_CABECALHO_TABELA =
            FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Font.BOLD, Color.BLACK);
    private static final Font FONTE_CELULA =
            FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Font.NORMAL, Color.BLACK);
    private static final Font FONTE_VAZIA =
            FontFactory.getFont(FontFactory.HELVETICA, 9, Font.ITALIC, CINZA_TEXTO);

    static {
        DecimalFormatSymbols simbolos = DecimalFormatSymbols.getInstance(new Locale("pt", "BR"));
        MOEDA = new DecimalFormat("#,##0.00", simbolos);
    }

    private final AnexoService anexos;
    private final ObraRepository obras;

    public RelatorioService(AnexoService anexos, ObraRepository obras) {
        this.anexos = anexos;
        this.obras = obras;
    }

    public byte[] ordemCompra(OrdemCompra ordem) {
        return ordemCompra(ordem, "Sistema");
    }

    public byte[] ordemCompra(OrdemCompra ordem, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        String assunto = ordem.getAssunto() == null || ordem.getAssunto().isBlank()
                ? null : ordem.getAssunto();
        String subtitulo = assunto == null
                ? "Nº " + ordem.getNumero()
                : assunto + " - Nº " + ordem.getNumero();
        Document documento = iniciar(saida, usuario, "Solicitação de Pagamento", subtitulo,
                ordem.getObra().getNome(), ordem.getCriadoEm(), false);

        secao(documento, "Dados para pagamento");
        camposCompactos(documento, List.of(
                new Campo("Assunto", valor(ordem.getAssunto())),
                new Campo("Valor total", "R$ " + MOEDA.format(ordem.getValorTotal())),
                new Campo("Fornecedor", ordem.getFornecedor().getNome()),
                new Campo("CNPJ/CPF", valor(ordem.getFornecedor().getDocumento())),
                new Campo("Tipo chave PIX", valor(ordem.getFornecedor().getTipoChavePix())),
                new Campo("Chave PIX", valor(ordem.getFornecedor().getChavePix()))
        ));

        if (ordem.getPedido() != null && !ordem.getPedido().getItens().isEmpty()) {
            secao(documento, "Itens da Ordem", Element.ALIGN_CENTER);
            List<String[]> linhas = new ArrayList<>();
            int numero = 1;
            for (PedidoItem item : ordem.getPedido().getItens()) {
                linhas.add(new String[]{
                        String.valueOf(numero++),
                        item.getDescricao(),
                        item.getQuantidade().stripTrailingZeros().toPlainString(),
                        item.getUnidade(),
                        item.getObservacao() == null ? "—" : item.getObservacao()
                });
            }
            tabela(documento,
                    new String[]{"#", "Descrição", "Quantidade", "Unidade", "Observação"},
                    new float[]{0.06f, 0.42f, 0.13f, 0.11f, 0.28f},
                    linhas);
        }

        anexo(documento, ordem.getAnexoCaminho(), ordem.getAnexoTipo());

        documento.close();
        return saida.toByteArray();
    }

    public byte[] prestacao(Prestacao prestacao, PrestacaoService.Resumo resumo) {
        return prestacao(prestacao, resumo, "Sistema");
    }

    public byte[] prestacao(Prestacao prestacao, PrestacaoService.Resumo resumo, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario, "Relatório de Prestação de Contas",
                prestacao.getTitulo(),
                prestacao.getObra() == null ? null : prestacao.getObra().getNome(),
                prestacao.getDataAbertura() == null
                        ? prestacao.getCriadoEm()
                        : prestacao.getDataAbertura().atStartOfDay());

        secao(documento, "Resumo Financeiro");
        boolean reembolso = resumo.saldo().signum() < 0;
        campos(documento, List.of(
                new Campo("Valor recebido", "R$ " + MOEDA.format(resumo.recebido())),
                new Campo("Total gasto", "R$ " + MOEDA.format(resumo.despesas())),
                new Campo(reembolso ? "Valor a Reembolsar" : "Saldo disponível",
                        "R$ " + MOEDA.format(resumo.saldo().abs()))
        ));

        secao(documento, "Despesas", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        for (PrestacaoLancamento lancamento : prestacao.getLancamentos()) {
            linhas.add(new String[]{
                    String.valueOf(lancamento.getNumero()),
                    lancamento.getDescricao(),
                    categoriaLancamento(lancamento),
                    lancamento.getData().format(DATA),
                    MOEDA.format(lancamento.getValor())
            });
        }
        tabela(documento,
                new String[]{"#", "Descrição", "Categoria", "Data", "Valor"},
                new float[]{0.08f, 0.42f, 0.20f, 0.15f, 0.15f},
                linhas);

        cuponsAnexados(documento, prestacao.getLancamentos());

        documento.close();
        return saida.toByteArray();
    }

    public byte[] diarias(Funcionario funcionario, List<Diaria> diarias,
                          LocalDate inicio, LocalDate fim, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario, "Diárias do Funcionário",
                "Obra: " + funcionario.getObra().getNome()
                        + " - Período: " + inicio.format(DATA) + " a " + fim.format(DATA),
                funcionario.getObra().getNome(), dataCriacaoDiarias(diarias));

        secao(documento, "Dados do Funcionário");
        List<Campo> campos = new ArrayList<>();
        campos.add(new Campo("Obra", funcionario.getObra().getNome()));
        campos.add(new Campo("Funcionário", funcionario.getNome()));
        campos.add(new Campo("CPF", funcionario.getCpf()));
        campos.add(new Campo("Função", valor(funcionario.getFuncao())));
        campos.add(new Campo("Período", inicio.format(DATA) + " a " + fim.format(DATA)));
        camposCompactos(documento, campos);

        secao(documento, "Diárias", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Diaria diaria : diarias) {
            linhas.add(new String[]{
                    diaria.getData().format(DATA),
                    MOEDA.format(diaria.getValor()),
                    MOEDA.format(diaria.getAdicional()),
                    MOEDA.format(diaria.total()),
                    diaria.getStatus().name()
            });
            total = total.add(diaria.total());
        }
        tabela(documento,
                new String[]{"Data", "Valor", "Adicional", "Total", "Status"},
                new float[]{0.18f, 0.18f, 0.18f, 0.18f, 0.28f},
                linhas);

        secao(documento, "Resumo");
        camposCompactos(documento, List.of(
                new Campo("Total no período", "R$ " + MOEDA.format(total)),
                new Campo("Quantidade de diárias", String.valueOf(diarias.size()))
        ));

        documento.close();
        return saida.toByteArray();
    }

    public byte[] diariasDaObra(Obra obra, List<Diaria> diarias,
                                LocalDate inicio, LocalDate fim, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario, "Diárias da Obra",
                "Obra: " + obra.getNome(), obra.getNome(), dataCriacaoDiarias(diarias));

        secao(documento, "Dados da Obra");
        camposCompactos(documento, List.of(
                new Campo("Obra", obra.getNome()),
                new Campo("Período", inicio.format(DATA) + " a " + fim.format(DATA))
        ));

        secao(documento, "Diárias", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Diaria diaria : diarias) {
            linhas.add(new String[]{
                    diaria.getFuncionario().getNome(),
                    diaria.getData().format(DATA),
                    MOEDA.format(diaria.getValor()),
                    MOEDA.format(diaria.getAdicional()),
                    MOEDA.format(diaria.total()),
                    diaria.getStatus().name()
            });
            total = total.add(diaria.total());
        }
        tabela(documento,
                new String[]{"Funcionário", "Data", "Valor", "Adicional", "Total", "Status"},
                new float[]{0.25f, 0.14f, 0.14f, 0.14f, 0.14f, 0.19f},
                linhas);

        secao(documento, "Resumo");
        camposCompactos(documento, List.of(
                new Campo("Total no período", "R$ " + MOEDA.format(total)),
                new Campo("Quantidade de diárias", String.valueOf(diarias.size()))
        ));

        documento.close();
        return saida.toByteArray();
    }

    public byte[] pagamentoDiarias(Obra obra, List<Diaria> diarias,
                                   boolean mostrarPix, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        LocalDate inicio = diarias.stream().map(Diaria::getData)
                .min(Comparator.naturalOrder()).orElse(null);
        LocalDate fim = diarias.stream().map(Diaria::getData)
                .max(Comparator.naturalOrder()).orElse(null);
        String periodo = inicio == null
                ? "—"
                : inicio.equals(fim)
                    ? inicio.format(DATA)
                    : inicio.format(DATA) + " a " + fim.format(DATA);

        Document documento = iniciar(saida, usuario, "Pagamento Diárias",
                "Obra: " + obra.getNome() + " - Período: " + periodo,
                obra.getNome(), dataCriacaoDiarias(diarias), false);

        record ResumoFuncionario(Funcionario funcionario, BigDecimal total, long quantidade) {
        }

        Map<Long, ResumoFuncionario> agrupado = new LinkedHashMap<>();
        for (Diaria diaria : diarias) {
            Funcionario funcionario = diaria.getFuncionario();
            agrupado.merge(funcionario.getId(),
                    new ResumoFuncionario(funcionario, diaria.total(), 1),
                    (atual, novo) -> new ResumoFuncionario(atual.funcionario(),
                            atual.total().add(novo.total()),
                            atual.quantidade() + novo.quantidade()));
        }

        List<ResumoFuncionario> resumos = agrupado.values().stream()
                .sorted(Comparator.comparing(r -> r.funcionario().getNome()))
                .toList();

        List<String[]> linhas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (ResumoFuncionario resumo : resumos) {
            Funcionario funcionario = resumo.funcionario();
            total = total.add(resumo.total());
            if (mostrarPix) {
                linhas.add(new String[]{
                        funcionario.getNome(),
                        MOEDA.format(resumo.total()),
                        rotuloTipoPix(funcionario.getTipoChavePix()),
                        valor(funcionario.getChavePix())
                });
            } else {
                linhas.add(new String[]{
                        funcionario.getNome(),
                        MOEDA.format(resumo.total())
                });
            }
        }

        if (mostrarPix) {
            tabela(documento,
                    new String[]{"Funcionário", "Valor", "Tipo chave PIX", "Chave PIX"},
                    new float[]{0.42f, 0.20f, 0.18f, 0.20f},
                    linhas, 10f);
        } else {
            tabela(documento,
                    new String[]{"Funcionário", "Valor"},
                    new float[]{0.70f, 0.30f},
                    linhas, 10f);
        }

        Paragraph valorTotal = new Paragraph(
                "Valor total: R$ " + MOEDA.format(total), FONTE_VALOR);
        valorTotal.setAlignment(Element.ALIGN_RIGHT);
        valorTotal.setSpacingBefore(8);
        valorTotal.setSpacingAfter(4);
        documento.add(valorTotal);

        documento.close();
        return saida.toByteArray();
    }

    public byte[] ferramentas(Obra obra, List<FerramentaService.FerramentaView> ferramentas,
                              String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario, "Relatório de Ferramentas",
                "Obra: " + obra.getNome(), obra.getNome(), dataCriacao(ferramentas));
        secao(documento, "Ferramentas", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        int numero = 1;
        for (FerramentaService.FerramentaView ferramenta : ferramentas) {
            linhas.add(new String[]{
                    String.valueOf(numero++),
                    ferramenta.nome(),
                    String.valueOf(ferramenta.quantidadeNaObra()),
                    valor(ferramenta.unidade()),
                    valor(ferramenta.observacao())
            });
        }
        tabela(documento,
                new String[]{"#", "Ferramenta", "Quantidade", "Unidade", "Observação"},
                new float[]{0.06f, 0.36f, 0.14f, 0.12f, 0.32f},
                linhas);

        documento.close();
        return saida.toByteArray();
    }

    public byte[] locacoes(Obra obra, List<LocacaoFerramentaService.LocacaoView> locacoes,
                           String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario,
                "Locação de Ferramentas e Equipamentos", "Obra: " + obra.getNome(),
                obra.getNome(), dataCriacao(locacoes));

        secao(documento, "Locações", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        for (LocacaoFerramentaService.LocacaoView locacao : locacoes) {
            linhas.add(new String[]{
                    locacao.fornecedorNome(),
                    locacao.descricao(),
                    locacao.quantidade().stripTrailingZeros().toPlainString(),
                    valor(locacao.unidade()),
                    "R$ " + MOEDA.format(locacao.valor()),
                    rotuloRecorrencia(locacao.recorrencia()),
                    rotuloStatusLocacao(locacao.status()),
                    data(locacao.dataInicio()),
                    data(locacao.dataVencimento())
            });
        }
        tabela(documento,
                new String[]{"Fornecedor", "Equip.", "Qtd.", "Un.", "Valor",
                        "Recorrência", "Status", "Início", "Vencimento"},
                new float[]{0.15f, 0.17f, 0.05f, 0.04f, 0.10f, 0.10f, 0.08f, 0.15f, 0.16f},
                linhas);

        documento.close();
        return saida.toByteArray();
    }

    public byte[] pedido(PedidoOrcamento pedido, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario, "Pedido de Orçamento",
                "Nº " + pedido.getNumero(), pedido.getObra().getNome(), pedido.getCriadoEm());

        secao(documento, "Dados do Pedido");
        camposCompactos(documento, List.of(
                new Campo("Fornecedor", valor(pedido.getFornecedor() != null
                        ? pedido.getFornecedor().getNome()
                        : pedido.getDestinatarioNome())),
                new Campo("CNPJ/CPF", valor(pedido.getFornecedor() != null
                        ? pedido.getFornecedor().getDocumento()
                        : null)),
                new Campo("Tipo chave PIX", valor(pedido.getFornecedor() != null
                        ? pedido.getFornecedor().getTipoChavePix()
                        : null)),
                new Campo("Chave PIX", valor(pedido.getFornecedor() != null
                        ? pedido.getFornecedor().getChavePix()
                        : null)),
                new Campo("Contato", valor(pedido.getFornecedor() != null
                        ? pedido.getFornecedor().getContato()
                        : pedido.getContato())),
                new Campo("Telefone", valor(pedido.getFornecedor() != null
                        ? pedido.getFornecedor().getTelefone()
                        : pedido.getContato()))
        ));

        secao(documento, "Dados do Solicitante");
        camposCompactos(documento, List.of(
                new Campo("Nome", valor(pedido.getSolicitanteNome())),
                new Campo("Telefone", valor(pedido.getSolicitanteTelefone()))
        ));

        secao(documento, "Itens do Pedido", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        int numero = 1;
        for (PedidoItem item : pedido.getItens()) {
            linhas.add(new String[]{
                    String.valueOf(numero++),
                    item.getDescricao(),
                    item.getQuantidade().stripTrailingZeros().toPlainString(),
                    item.getUnidade(),
                    item.getObservacao() == null ? "—" : item.getObservacao()
            });
        }
        tabela(documento,
                new String[]{"#", "Descrição", "Quantidade", "Unidade", "Observação"},
                new float[]{0.06f, 0.42f, 0.13f, 0.11f, 0.28f},
                linhas);

        documento.close();
        return saida.toByteArray();
    }

    /**
     * Listagem dos gastos com os mesmos filtros da tela (obra, categoria e
     * período), exibindo o total do período no rodapé do documento.
     */
    public byte[] gastos(List<Gasto> gastos, BigDecimal total, Obra obra,
                         CategoriaGasto categoria, LocalDate inicio, LocalDate fim,
                         String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        String obraNome = obra == null ? null : obra.getNome();
        Document documento = iniciar(saida, usuario, "Relatório de Gastos",
                "Obra: " + (obraNome == null ? "Todas as obras" : obraNome)
                        + " - Categoria: " + rotuloCategoriaGasto(categoria),
                obraNome, dataCriacaoGastos(gastos));

        secao(documento, "Filtros");
        camposCompactos(documento, List.of(
                new Campo("Obra", obraNome == null ? "Todas as obras" : obraNome),
                new Campo("Categoria", rotuloCategoriaGasto(categoria)),
                new Campo("Período", periodo(inicio, fim)),
                new Campo("Quantidade de gastos", String.valueOf(gastos.size()))
        ));

        secao(documento, "Gastos", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        for (Gasto gasto : gastos) {
            linhas.add(new String[]{
                    data(gasto.getData()),
                    gasto.getObra().getNome(),
                    gasto.getDescricao(),
                    valor(gasto.getFornecedorNome()),
                    rotuloCategoriaGasto(gasto.getCategoria()),
                    rotuloOrigemGasto(gasto.getOrigemTipo()),
                    MOEDA.format(gasto.getValor())
            });
        }
        tabela(documento,
                new String[]{"Data", "Obra", "Descrição", "Fornecedor", "Categoria",
                        "Origem", "Valor"},
                new float[]{0.11f, 0.19f, 0.27f, 0.16f, 0.11f, 0.08f, 0.08f},
                linhas);

        Paragraph valorTotal = new Paragraph(
                "Total no período: R$ " + MOEDA.format(total), FONTE_VALOR);
        valorTotal.setAlignment(Element.ALIGN_RIGHT);
        valorTotal.setSpacingBefore(8);
        valorTotal.setSpacingAfter(4);
        documento.add(valorTotal);

        documento.close();
        return saida.toByteArray();
    }

    /**
     * Listagem dos fornecedores cadastrados, com dados de contato, chave PIX
     * (quando o usuário pode vê-la) e obras liberadas.
     */
    public byte[] fornecedores(List<Fornecedor> fornecedores, boolean mostrarPix,
                               String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario, "Relatório de Fornecedores",
                "Fornecedores cadastrados", null,
                dataCriacaoRegistros(fornecedores.stream()
                        .map(Fornecedor::getCriadoEm).toList()));

        secao(documento, "Fornecedores", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        List<String[]> linhasPix = new ArrayList<>();
        for (Fornecedor fornecedor : fornecedores) {
            linhas.add(new String[]{
                    fornecedor.getNome(),
                    fornecedor.getTipoDocumento() + " "
                            + documentoComMascara(fornecedor.getTipoDocumento(),
                                    fornecedor.getDocumento()),
                    valor(fornecedor.getContato()),
                    valor(fornecedor.getTelefone()),
                    valor(fornecedor.getEmail()),
                    valor(fornecedor.getStatus() == null ? null
                            : rotuloStatus(fornecedor.getStatus())),
                    obrasDoFornecedor(fornecedor)
            });
            if (mostrarPix) {
                linhasPix.add(new String[]{
                        fornecedor.getNome(),
                        rotuloTipoPix(fornecedor.getTipoChavePix()),
                        valor(fornecedor.getChavePix())
                });
            }
        }
        tabela(documento,
                new String[]{"Fornecedor", "CNPJ/CPF", "Contato", "Telefone", "E-mail",
                        "Status", "Obras"},
                new float[]{0.20f, 0.17f, 0.13f, 0.13f, 0.17f, 0.08f, 0.12f},
                linhas);

        if (mostrarPix) {
            secao(documento, "Chaves PIX", Element.ALIGN_CENTER);
            tabela(documento,
                    new String[]{"Fornecedor", "Tipo chave PIX", "Chave PIX"},
                    new float[]{0.36f, 0.20f, 0.44f},
                    linhasPix);
        }

        documento.close();
        return saida.toByteArray();
    }

    /**
     * Listagem dos funcionários cadastrados de uma ou de mais obras.
     */
    public byte[] funcionarios(List<Funcionario> funcionarios, boolean mostrarPix,
                               String obra, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario, "Relatório de Funcionários",
                "Obra: " + (obra == null ? "Todas as obras" : obra), obra,
                dataCriacaoRegistros(funcionarios.stream()
                        .map(Funcionario::getCriadoEm).toList()));

        secao(documento, "Funcionários", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        List<String[]> linhasPix = new ArrayList<>();
        for (Funcionario funcionario : funcionarios) {
            linhas.add(new String[]{
                    funcionario.getNome(),
                    documentoComMascara(TipoDocumento.CPF, funcionario.getCpf()),
                    funcionario.getObra().getNome(),
                    valor(funcionario.getFuncao()),
                    valor(funcionario.getTelefone()),
                    funcionario.getValorDiaria() == null
                            ? "—" : "R$ " + MOEDA.format(funcionario.getValorDiaria()),
                    valor(funcionario.getStatus() == null ? null
                            : rotuloStatus(funcionario.getStatus()))
            });
            if (mostrarPix) {
                linhasPix.add(new String[]{
                        funcionario.getNome(),
                        rotuloTipoPix(funcionario.getTipoChavePix()),
                        valor(funcionario.getChavePix())
                });
            }
        }
        tabela(documento,
                new String[]{"Funcionário", "CPF", "Obra", "Função", "Telefone",
                        "Diária", "Status"},
                new float[]{0.22f, 0.15f, 0.18f, 0.14f, 0.13f, 0.11f, 0.07f},
                linhas);

        if (mostrarPix) {
            secao(documento, "Chaves PIX", Element.ALIGN_CENTER);
            tabela(documento,
                    new String[]{"Funcionário", "Tipo chave PIX", "Chave PIX"},
                    new float[]{0.36f, 0.20f, 0.44f},
                    linhasPix);
        }

        documento.close();
        return saida.toByteArray();
    }

    /**
     * Listagem dos usuários cadastrados, com perfil, status, permissões e obras.
     */
    public byte[] usuarios(List<AcessoService.UsuarioView> usuarios, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Document documento = iniciar(saida, usuario, "Relatório de Usuários",
                "Usuários cadastrados", null,
                dataCriacaoRegistros(usuarios.stream()
                        .map(AcessoService.UsuarioView::criadoEm).toList()));

        secao(documento, "Usuários", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        for (AcessoService.UsuarioView usuarioView : usuarios) {
            linhas.add(new String[]{
                    usuarioView.nome(),
                    usuarioView.email(),
                    usuarioView.perfil() == Perfil.ADMIN
                            ? "Admin. total" : "Usuário",
                    usuarioView.perfil() == Perfil.ADMIN
                            ? "Acesso total" : rotulosPermissoes(usuarioView.permissoes()),
                    obrasUsuario(usuarioView.obras()),
                    usuarioView.status() == null ? "—" : rotuloStatus(usuarioView.status())
            });
        }
        tabela(documento,
                new String[]{"Nome", "E-mail", "Perfil", "Permissões", "Obras", "Status"},
                new float[]{0.22f, 0.27f, 0.11f, 0.26f, 0.09f, 0.05f},
                linhas);

        documento.close();
        return saida.toByteArray();
    }

    /**
     * Listagem dos pagamentos com os mesmos filtros da tela. O cabeçalho
     * mostra a data de criação do pagamento mais recente listado.
     */
    public byte[] pagamentos(List<PagamentoService.PagamentoView> pagamentos, Obra obra,
                             TipoPagamento tipo, StatusPagamento status,
                             LocalDate inicio, LocalDate fim, String usuario) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        String obraNome = obra == null ? null : obra.getNome();
        Document documento = iniciar(saida, usuario, "Pagamentos Realizados",
                "Obra: " + (obraNome == null ? "Todas as obras" : obraNome),
                obraNome, dataCriacaoPagamentos(pagamentos));

        secao(documento, "Filtros");
        camposCompactos(documento, List.of(
                new Campo("Obra", obraNome == null ? "Todas as obras" : obraNome),
                new Campo("Tipo", rotuloTipoPagamento(tipo)),
                new Campo("Status", rotuloStatusPagamento(status)),
                new Campo("Período de pagamento", periodo(inicio, fim))
        ));

        secao(documento, "Pagamentos", Element.ALIGN_CENTER);
        List<String[]> linhas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (PagamentoService.PagamentoView pagamento : pagamentos) {
            boolean pago = pagamento.status() == StatusPagamento.PAGO;
            if (pago) {
                total = total.add(pagamento.valor());
            }
            linhas.add(new String[]{
                    pagamento.favorecido(),
                    rotuloTipoPagamento(pagamento.tipo()),
                    pagamento.obraId() == null ? "—" : nomeObra(pagamento.obraId()),
                    pagamento.periodoInicio() == null
                            ? "—"
                            : data(pagamento.periodoInicio()) + " a " + data(pagamento.periodoFim()),
                    pagamento.pagoEm() == null
                            ? dataHora(pagamento.criadoEm())
                            : dataHora(pagamento.pagoEm()),
                    "R$ " + MOEDA.format(pagamento.valor()),
                    rotuloStatusPagamento(pagamento.status())
            });
        }
        tabela(documento,
                new String[]{"Favorecido", "Tipo", "Obra", "Período", "Data pagamento",
                        "Valor", "Status"},
                new float[]{0.24f, 0.13f, 0.15f, 0.18f, 0.13f, 0.10f, 0.07f},
                linhas);

        Paragraph valorTotal = new Paragraph(
                "Total pago: R$ " + MOEDA.format(total), FONTE_VALOR);
        valorTotal.setAlignment(Element.ALIGN_RIGHT);
        valorTotal.setSpacingBefore(8);
        valorTotal.setSpacingAfter(4);
        documento.add(valorTotal);

        documento.close();
        return saida.toByteArray();
    }

    private Document iniciar(ByteArrayOutputStream saida, String usuario,
                             String titulo, String subtitulo) {
        return iniciar(saida, usuario, titulo, subtitulo, true);
    }

    private Document iniciar(ByteArrayOutputStream saida, String usuario,
                             String titulo, String subtitulo, boolean linhaSeparadora) {
        return iniciar(saida, usuario, titulo, subtitulo, null, null, linhaSeparadora);
    }

    /**
     * Cabeçalho com a obra e a data de criação do documento, usados nos
     * relatórios que não trazem esses dados no corpo.
     */
    private Document iniciar(ByteArrayOutputStream saida, String usuario, String titulo,
                             String subtitulo, String obra, LocalDateTime criadoEm) {
        return iniciar(saida, usuario, titulo, subtitulo, obra, criadoEm, true);
    }

    private Document iniciar(ByteArrayOutputStream saida, String usuario, String titulo,
                             String subtitulo, String obra, LocalDateTime criadoEm,
                             boolean linhaSeparadora) {
        LocalDateTime geradoEm = LocalDateTime.now();
        Document documento = new Document(PageSize.A4, 52, 52, 48, 64);
        PdfWriter writer = PdfWriter.getInstance(documento, saida);
        writer.setPageEvent(new Rodape(geradoEm));
        documento.addTitle(titulo);
        documento.addAuthor(usuario == null || usuario.isBlank() ? "Sistema" : usuario);
        documento.addCreator("SGO");
        documento.open();
        cabecalho(documento, titulo, subtitulo, geradoEm, obra, criadoEm, linhaSeparadora);
        return documento;
    }

    private void cabecalho(Document documento, String titulo, String subtitulo,
                           LocalDateTime geradoEm, String obra, LocalDateTime criadoEm,
                           boolean linhaSeparadora) {
        Paragraph paragrafoTitulo = new Paragraph(titulo, FONTE_TITULO);
        paragrafoTitulo.setAlignment(Element.ALIGN_CENTER);
        paragrafoTitulo.setSpacingAfter(2);
        documento.add(paragrafoTitulo);

        if (subtitulo != null && !subtitulo.isBlank()) {
            Paragraph paragrafoSubtitulo = new Paragraph(subtitulo, FONTE_SUBTITULO);
            paragrafoSubtitulo.setAlignment(Element.ALIGN_CENTER);
            paragrafoSubtitulo.setSpacingAfter(1);
            documento.add(paragrafoSubtitulo);
        }

        if (obra != null && !obra.isBlank()
                && (subtitulo == null || !subtitulo.contains(obra))) {
            Paragraph paragrafoObra = new Paragraph(obra, FONTE_GERADO);
            paragrafoObra.setAlignment(Element.ALIGN_CENTER);
            paragrafoObra.setSpacingAfter(0);
            documento.add(paragrafoObra);
        }

        if (criadoEm != null) {
            Paragraph paragrafoData = new Paragraph(
                    "Data de criação: " + criadoEm.format(DATA_HORA), FONTE_GERADO);
            paragrafoData.setAlignment(Element.ALIGN_CENTER);
            paragrafoData.setSpacingAfter(0);
            documento.add(paragrafoData);
        }

        if (linhaSeparadora) {
            linha(documento, 8, 12);
        }
    }

    private void secao(Document documento, String texto) {
        secao(documento, texto, Element.ALIGN_LEFT);
    }

    private void secao(Document documento, String texto, int alinhamento) {
        Paragraph paragrafo = new Paragraph(texto, FONTE_SECAO);
        paragrafo.setAlignment(alinhamento);
        paragrafo.setSpacingBefore(8);
        paragrafo.setSpacingAfter(2);
        documento.add(paragrafo);
    }

    private void campos(Document documento, List<Campo> campos) {
        PdfPTable tabela = new PdfPTable(new float[]{0.30f, 0.70f});
        tabela.setWidthPercentage(100);
        tabela.setSpacingBefore(2);
        tabela.setSpacingAfter(8);

        boolean primeiro = true;
        for (Campo campo : campos) {
            int borda = primeiro
                    ? Rectangle.TOP | Rectangle.BOTTOM
                    : Rectangle.BOTTOM;

            PdfPCell rotulo = new PdfPCell(new Phrase(campo.rotulo(), FONTE_ROTULO));
            rotulo.setBorder(borda);
            rotulo.setBorderColor(CINZA_LINHA);
            rotulo.setPaddingTop(7);
            rotulo.setPaddingBottom(7);
            rotulo.setPaddingLeft(0);
            rotulo.setPaddingRight(8);
            rotulo.setVerticalAlignment(Element.ALIGN_MIDDLE);
            tabela.addCell(rotulo);

            PdfPCell valor = new PdfPCell(new Phrase(campo.valor(), FONTE_VALOR));
            valor.setBorder(borda);
            valor.setBorderColor(CINZA_LINHA);
            valor.setPaddingTop(7);
            valor.setPaddingBottom(7);
            valor.setPaddingLeft(0);
            valor.setPaddingRight(0);
            valor.setVerticalAlignment(Element.ALIGN_MIDDLE);
            tabela.addCell(valor);

            primeiro = false;
        }

        documento.add(tabela);
    }

    /**
     * Exibe os campos em duas colunas de rótulo/valor por linha, reduzindo
     * pela metade a altura ocupada em relação ao layout de uma coluna.
     */
    private void camposCompactos(Document documento, List<Campo> campos) {
        camposCompactos(documento, campos, true);
    }

    private void camposCompactos(Document documento, List<Campo> campos, boolean bordaSuperior) {
        PdfPTable tabela = new PdfPTable(new float[]{0.20f, 0.30f, 0.20f, 0.30f});
        tabela.setWidthPercentage(100);
        tabela.setSpacingBefore(bordaSuperior ? 2 : 0);
        tabela.setSpacingAfter(4);

        boolean primeiro = true;
        for (int i = 0; i < campos.size(); i += 2) {
            Campo esquerda = campos.get(i);
            Campo direita = i + 1 < campos.size() ? campos.get(i + 1) : null;
            int borda = primeiro && bordaSuperior
                    ? Rectangle.TOP | Rectangle.BOTTOM
                    : Rectangle.BOTTOM;

            tabela.addCell(celulaCompacta(esquerda.rotulo(), FONTE_ROTULO, borda, false, true));
            tabela.addCell(celulaCompacta(esquerda.valor(), FONTE_VALOR, borda, false, false));
            if (direita != null) {
                tabela.addCell(celulaCompacta(direita.rotulo(), FONTE_ROTULO, borda, true, true));
                tabela.addCell(celulaCompacta(direita.valor(), FONTE_VALOR, borda, true, false));
            } else {
                PdfPCell vazio = celulaCompacta("", FONTE_VALOR, borda, true, false);
                vazio.setColspan(2);
                tabela.addCell(vazio);
            }
            primeiro = false;
        }

        documento.add(tabela);
    }

    private PdfPCell celulaCompacta(String texto, Font fonte, int borda,
                                    boolean colunaDireita, boolean rotulo) {
        PdfPCell celula = new PdfPCell(new Phrase(texto, fonte));
        celula.setBorder(borda);
        celula.setBorderColor(CINZA_LINHA);
        celula.setPaddingTop(5);
        celula.setPaddingBottom(5);
        celula.setPaddingLeft(colunaDireita ? 12 : 0);
        celula.setPaddingRight(rotulo ? 4 : (colunaDireita ? 0 : 12));
        celula.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return celula;
    }

    /**
     * Duas colunas independentes de rótulo/valor: a esquerda e a direita são
     * empilhadas separadamente, cada uma com suas próprias linhas horizontais.
     */
    private void camposDuasColunas(Document documento, List<Campo> esquerda,
                                   List<Campo> direita) {
        int linhas = Math.max(esquerda.size(), direita.size());
        if (linhas == 0) {
            return;
        }

        PdfPTable tabela = new PdfPTable(new float[]{0.20f, 0.30f, 0.20f, 0.30f});
        tabela.setWidthPercentage(100);
        tabela.setSpacingBefore(2);
        tabela.setSpacingAfter(4);

        for (int i = 0; i < linhas; i++) {
            int borda = i == 0 ? Rectangle.TOP | Rectangle.BOTTOM : Rectangle.BOTTOM;
            Campo itemEsquerda = i < esquerda.size() ? esquerda.get(i) : null;
            Campo itemDireita = i < direita.size() ? direita.get(i) : null;

            if (itemEsquerda == null) {
                PdfPCell vazio = celulaCompacta("", FONTE_VALOR, Rectangle.NO_BORDER, false, false);
                vazio.setColspan(2);
                tabela.addCell(vazio);
            } else {
                tabela.addCell(celulaCompacta(itemEsquerda.rotulo(), FONTE_ROTULO, borda, false, true));
                tabela.addCell(celulaCompacta(itemEsquerda.valor(), FONTE_VALOR, borda, false, false));
            }

            if (itemDireita == null) {
                PdfPCell vazio = celulaCompacta("", FONTE_VALOR, borda, true, false);
                vazio.setColspan(2);
                tabela.addCell(vazio);
            } else {
                tabela.addCell(celulaCompacta(itemDireita.rotulo(), FONTE_ROTULO, borda, true, true));
                tabela.addCell(celulaCompacta(itemDireita.valor(), FONTE_VALOR, borda, true, false));
            }
        }

        documento.add(tabela);
    }

    /**
     * Campos em uma única coluna, usados quando um valor precisa ficar
     * alinhado logo abaixo do outro (ex.: tipo e chave PIX).
     */
    private void camposEmpilhados(Document documento, List<Campo> campos) {
        PdfPTable tabela = new PdfPTable(new float[]{0.20f, 0.80f});
        tabela.setWidthPercentage(100);
        tabela.setSpacingBefore(0);
        tabela.setSpacingAfter(0);

        for (Campo campo : campos) {
            PdfPCell rotulo = celulaEmpilhada(campo.rotulo(), FONTE_ROTULO, true);
            tabela.addCell(rotulo);
            tabela.addCell(celulaEmpilhada(campo.valor(), FONTE_VALOR, false));
        }

        documento.add(tabela);
    }

    private PdfPCell celulaEmpilhada(String texto, Font fonte, boolean rotulo) {
        PdfPCell celula = new PdfPCell(new Phrase(texto, fonte));
        celula.setBorder(Rectangle.BOTTOM);
        celula.setBorderColor(CINZA_LINHA);
        celula.setPaddingTop(5);
        celula.setPaddingBottom(5);
        celula.setPaddingLeft(0);
        celula.setPaddingRight(rotulo ? 8 : 0);
        celula.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return celula;
    }

    private void tabela(Document documento, String[] titulos, float[] larguras,
                        List<String[]> linhas) {
        tabela(documento, titulos, larguras, linhas, 2);
    }

    private void tabela(Document documento, String[] titulos, float[] larguras,
                        List<String[]> linhas, float espacoAntes) {
        if (linhas.isEmpty()) {
            Paragraph vazio = new Paragraph("Nenhum registro.", FONTE_VAZIA);
            vazio.setSpacingBefore(espacoAntes);
            vazio.setSpacingAfter(8);
            documento.add(vazio);
            return;
        }

        PdfPTable tabela = new PdfPTable(larguras);
        tabela.setWidthPercentage(100);
        tabela.setHeaderRows(1);
        tabela.setSpacingBefore(espacoAntes);
        tabela.setSpacingAfter(8);

        for (int i = 0; i < titulos.length; i++) {
            PdfPCell celula = new PdfPCell(new Phrase(titulos[i], FONTE_CABECALHO_TABELA));
            celula.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            celula.setBorderColor(CINZA_LINHA_ESCURA);
            celula.setPaddingTop(6);
            celula.setPaddingBottom(6);
            celula.setPaddingLeft(2);
            celula.setPaddingRight(4);
            celula.setHorizontalAlignment(Element.ALIGN_LEFT);
            celula.setVerticalAlignment(Element.ALIGN_MIDDLE);
            tabela.addCell(celula);
        }

        for (String[] linha : linhas) {
            for (int i = 0; i < titulos.length; i++) {
                String texto = i < linha.length && linha[i] != null ? linha[i] : "—";
                PdfPCell celula = new PdfPCell(new Phrase(texto, FONTE_CELULA));
                celula.setBorder(Rectangle.BOTTOM);
                celula.setBorderColor(CINZA_LINHA);
                celula.setPaddingTop(6);
                celula.setPaddingBottom(6);
                celula.setPaddingLeft(2);
                celula.setPaddingRight(4);
                celula.setHorizontalAlignment(Element.ALIGN_LEFT);
                celula.setVerticalAlignment(Element.ALIGN_MIDDLE);
                tabela.addCell(celula);
            }
        }

        documento.add(tabela);
    }

    private void anexo(Document documento, String caminho, String tipo) {
        if (caminho == null || caminho.isBlank()) {
            return;
        }

        if (tipo != null && tipo.startsWith("image/")) {
            try {
                imagemAnexo(documento, Image.getInstance(anexos.resolver(caminho).toString()));
                return;
            } catch (Exception e) {
                avisoAnexo(documento, "Não foi possível carregar a imagem anexada.");
                return;
            }
        }

        if (tipo != null && tipo.equals("application/pdf")) {
            try {
                imagemAnexo(documento, Image.getInstance(
                        PdfPreview.primeiraPaginaPng(anexos.resolver(caminho), 150)));
                return;
            } catch (Exception e) {
                // Sem pré-visualização: cai no aviso textual abaixo.
            }
        }

        secao(documento, "ANEXO DO PEDIDO DE ORÇAMENTO");
        String nome = caminho.contains("/")
                ? caminho.substring(caminho.lastIndexOf('/') + 1)
                : caminho;
        Paragraph aviso = new Paragraph("Anexo em PDF: " + nome, FONTE_CELULA);
        aviso.setSpacingAfter(8);
        documento.add(aviso);
    }

    private void imagemAnexo(Document documento, Image imagem) throws Exception {
        float larguraDisponivel = documento.getPageSize().getWidth()
                - documento.leftMargin() - documento.rightMargin();
        float alturaDisponivel = documento.getPageSize().getHeight()
                - documento.topMargin() - documento.bottomMargin() - 48;
        imagem.scaleToFit(larguraDisponivel, Math.max(120, alturaDisponivel));
        imagem.setAlignment(Element.ALIGN_CENTER);

        PdfPTable tabela = new PdfPTable(1);
        tabela.setWidthPercentage(100);
        tabela.setKeepTogether(true);
        PdfPCell celula = new PdfPCell();
        celula.setBorder(Rectangle.NO_BORDER);
        Paragraph titulo = new Paragraph("ANEXO DO PEDIDO DE ORÇAMENTO", FONTE_SECAO);
        titulo.setSpacingBefore(8);
        titulo.setSpacingAfter(6);
        celula.addElement(titulo);
        celula.addElement(imagem);
        tabela.addCell(celula);
        documento.add(tabela);
    }

    private void avisoAnexo(Document documento, String texto) {
        secao(documento, "ANEXO DO PEDIDO DE ORÇAMENTO");
        Paragraph aviso = new Paragraph(texto, FONTE_VAZIA);
        aviso.setSpacingAfter(8);
        documento.add(aviso);
    }

    private void linha(Document documento, float espacoAntes, float espacoDepois) {
        Paragraph paragrafo = new Paragraph();
        paragrafo.setSpacingBefore(espacoAntes);
        paragrafo.setSpacingAfter(espacoDepois);
        paragrafo.add(new Chunk(new LineSeparator(
                0.6f, 100, CINZA_LINHA, Element.ALIGN_CENTER, 0)));
        documento.add(paragrafo);
    }

    private String dataHora(LocalDateTime valor) {
        return valor == null ? "—" : valor.format(DATA_HORA);
    }

    /**
     * Data de criação mais recente entre os itens listados. Nos relatórios por
     * obra (ferramentas e locações), o cabeçalho mostra quando o registro mais
     * recente do documento foi criado; sem itens, usa o momento da emissão.
     */
    private LocalDateTime dataCriacao(List<?> itens) {
        if (itens == null || itens.isEmpty()) {
            return LocalDateTime.now();
        }
        List<LocalDateTime> datas = new ArrayList<>();
        for (Object item : itens) {
            String texto = null;
            if (item instanceof FerramentaService.FerramentaView ferramenta) {
                texto = ferramenta.criadoEm();
            } else if (item instanceof LocacaoFerramentaService.LocacaoView locacao) {
                texto = locacao.criadoEm();
            }
            if (texto != null && !texto.isBlank()) {
                try {
                    datas.add(LocalDateTime.parse(texto));
                } catch (RuntimeException ignorada) {
                    // Data inválida não impede a emissão do relatório.
                }
            }
        }
        return datas.stream().max(Comparator.naturalOrder()).orElseGet(LocalDateTime::now);
    }

    private String data(LocalDate valor) {
        return valor == null ? "—" : valor.format(DATA);
    }

    private String valor(String texto) {
        return texto == null || texto.isBlank() ? "—" : texto;
    }

    private String categoriaLancamento(PrestacaoLancamento lancamento) {
        if (lancamento.getCategoriaNome() != null && !lancamento.getCategoriaNome().isBlank()) {
            return lancamento.getCategoriaNome();
        }
        return rotuloCategoriaDespesa(lancamento.getCategoria());
    }

    private String rotuloStatusLocacao(StatusLocacao status) {
        if (status == null) {
            return "—";
        }
        return switch (status) {
            case PENDENTE -> "Pendente";
            case ENVIADA_PAGAMENTO -> "Enviada para pagamento";
            case PAGO -> "Pago";
            case ENCERRADA -> "Encerrada";
        };
    }

    private String rotuloRecorrencia(RecorrenciaLocacao recorrencia) {
        if (recorrencia == null) {
            return "—";
        }
        return switch (recorrencia) {
            case DIARIA -> "Diária";
            case SEMANAL -> "Semanal";
            case QUINZENAL -> "Quinzenal";
            case MENSAL -> "Mensal";
        };
    }

    private String rotuloCategoriaDespesa(CategoriaDespesa categoria) {
        if (categoria == null) {
            return "—";
        }
        return switch (categoria) {
            case ALIMENTACAO -> "Alimentação";
            case TRANSPORTE -> "Transporte";
            case MATERIAL -> "Material";
            case SERVICO -> "Serviço";
            case OUTRO -> "Outro";
        };
    }

    private void cuponsAnexados(Document documento, List<PrestacaoLancamento> lancamentos) {
        List<PrestacaoLancamento> comAnexo = lancamentos.stream()
                .filter(l -> l.getAnexoCaminho() != null && !l.getAnexoCaminho().isBlank())
                .toList();
        if (comAnexo.isEmpty()) {
            return;
        }

        secao(documento, "Cupons Anexados");
        PdfPTable tabela = new PdfPTable(3);
        tabela.setWidthPercentage(100);
        tabela.setSpacingBefore(2);
        tabela.setSpacingAfter(8);

        for (PrestacaoLancamento lancamento : comAnexo) {
            PdfPCell celula = new PdfPCell();
            celula.setBorder(Rectangle.NO_BORDER);
            celula.setPadding(4);

            Paragraph titulo = new Paragraph("#" + lancamento.getNumero() + " - "
                    + lancamento.getDescricao(), FONTE_CABECALHO_TABELA);
            titulo.setSpacingAfter(2);
            celula.addElement(titulo);

            Paragraph data = new Paragraph(lancamento.getData().format(DATA), FONTE_ROTULO);
            data.setSpacingAfter(4);
            celula.addElement(data);

            try {
                Image imagem = imagemCupom(lancamento);
                if (imagem != null) {
                    imagem.scaleToFit(150, 110);
                    imagem.setAlignment(Element.ALIGN_CENTER);
                    celula.addElement(imagem);
                } else {
                    celula.addElement(new Paragraph("Anexo indisponível.", FONTE_VAZIA));
                }
            } catch (Exception e) {
                celula.addElement(new Paragraph("Anexo indisponível.", FONTE_VAZIA));
            }
            tabela.addCell(celula);
        }

        int resto = comAnexo.size() % 3;
        if (resto != 0) {
            for (int i = 0; i < 3 - resto; i++) {
                PdfPCell vazio = new PdfPCell(new Phrase("", FONTE_CELULA));
                vazio.setBorder(Rectangle.NO_BORDER);
                tabela.addCell(vazio);
            }
        }
        documento.add(tabela);
    }

    private Image imagemCupom(PrestacaoLancamento lancamento) throws Exception {
        String tipo = lancamento.getAnexoTipo() == null ? "" : lancamento.getAnexoTipo();
        if (tipo.startsWith("image/")) {
            return Image.getInstance(anexos.resolver(lancamento.getAnexoCaminho()).toString());
        }
        if (tipo.equals("application/pdf")) {
            return Image.getInstance(PdfPreview.primeiraPaginaPng(
                    anexos.resolver(lancamento.getAnexoCaminho()), 120));
        }
        return null;
    }

    private String rotuloCategoriaGasto(CategoriaGasto categoria) {
        if (categoria == null) {
            return "—";
        }
        return switch (categoria) {
            case DIARIA -> "Diária";
            case COMPRA -> "Compra";
            case ALIMENTACAO -> "Alimentação";
            case TRANSPORTE -> "Transporte";
            case MATERIAL -> "Material";
            case SERVICO -> "Serviço";
            case OUTRO -> "Outro";
            case LOCACAO -> "Locação";
        };
    }

    private String rotuloOrigemGasto(OrigemGasto origem) {
        if (origem == null) {
            return "—";
        }
        return switch (origem) {
            case PAGAMENTO -> "Pagamento";
            case LANCAMENTO -> "Lançamento";
            case LOCACAO -> "Locação";
        };
    }

    private LocalDateTime dataCriacaoRegistros(List<LocalDateTime> datas) {
        return datas.stream()
                .filter(java.util.Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElseGet(LocalDateTime::now);
    }

    private LocalDateTime dataCriacaoDiarias(List<Diaria> diarias) {
        return dataCriacaoRegistros(diarias.stream()
                .map(Diaria::getCriadoEm)
                .toList());
    }

    /**
     * Gastos não guardam a data de criação do registro; a data da despesa é a
     * mais próxima disso, então o cabeçalho usa a mais recente do período.
     */
    private LocalDateTime dataCriacaoGastos(List<Gasto> gastos) {
        return gastos.stream()
                .map(Gasto::getData)
                .filter(java.util.Objects::nonNull)
                .max(Comparator.naturalOrder())
                .map(LocalDate::atStartOfDay)
                .orElseGet(LocalDateTime::now);
    }

    private LocalDateTime dataCriacaoPagamentos(
            List<PagamentoService.PagamentoView> pagamentos) {
        return dataCriacaoRegistros(pagamentos.stream()
                .map(PagamentoService.PagamentoView::criadoEm)
                .toList());
    }

    private String nomeObra(Long obraId) {
        return obras.findById(obraId).map(Obra::getNome).orElse("—");
    }

    private String rotuloTipoPagamento(TipoPagamento tipo) {
        if (tipo == null) {
            return "Todos";
        }
        return switch (tipo) {
            case DIARIA -> "Diária";
            case ORDEM_COMPRA -> "Ordem de compra";
        };
    }

    private String rotuloStatusPagamento(StatusPagamento status) {
        if (status == null) {
            return "Todos";
        }
        return status == StatusPagamento.PAGO ? "Pago" : "Pendente";
    }

    private String periodo(LocalDate inicio, LocalDate fim) {
        if (inicio == null && fim == null) {
            return "Todo o período";
        }
        if (inicio == null) {
            return "Até " + fim.format(DATA);
        }
        if (fim == null) {
            return "A partir de " + inicio.format(DATA);
        }
        return inicio.format(DATA) + " a " + fim.format(DATA);
    }

    private String rotuloStatus(StatusUsuario status) {
        return status == StatusUsuario.ATIVO ? "Ativo" : "Inativo";
    }

    private String rotulosPermissoes(Set<Permissao> permissoes) {
        if (permissoes == null || permissoes.isEmpty()) {
            return "Sem acesso";
        }
        return permissoes.stream()
                .map(Permissao::getRotulo)
                .sorted()
                .collect(Collectors.joining(", "));
    }

    private String obrasUsuario(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return "—";
        }
        return obrasPorId(ids);
    }

    private String obrasDoFornecedor(Fornecedor fornecedor) {
        Set<Long> ids = fornecedor.getObras().stream()
                .map(Obra::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return ids.isEmpty() ? "—" : obrasPorId(ids);
    }

    private String obrasPorId(Set<Long> ids) {
        List<String> nomes = obras.findAll().stream()
                .filter(obra -> ids.contains(obra.getId()))
                .map(Obra::getNome)
                .sorted()
                .toList();
        return nomes.isEmpty() ? "—" : String.join(", ", nomes);
    }

    private String documentoComMascara(TipoDocumento tipo, String documento) {
        if (documento == null || documento.isBlank()) {
            return "—";
        }
        if (tipo == TipoDocumento.CPF && documento.length() == 11) {
            return documento.substring(0, 3) + "." + documento.substring(3, 6) + "."
                    + documento.substring(6, 9) + "-" + documento.substring(9);
        }
        if (tipo == TipoDocumento.CNPJ && documento.length() == 14) {
            return documento.substring(0, 2) + "." + documento.substring(2, 5) + "."
                    + documento.substring(5, 8) + "/" + documento.substring(8, 12) + "-"
                    + documento.substring(12);
        }
        return documento;
    }

    private String rotuloTipoPix(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return "—";
        }
        return switch (tipo.toUpperCase(Locale.ROOT)) {
            case "CPF" -> "CPF";
            case "CNPJ" -> "CNPJ";
            case "EMAIL", "E_MAIL" -> "E-mail";
            case "TELEFONE", "CELULAR" -> "Telefone";
            case "ALEATORIA" -> "Aleatória";
            default -> tipo;
        };
    }

    private record Campo(String rotulo, String valor) {
    }

    private static final class Rodape extends PdfPageEventHelper {
        private final LocalDateTime geradoEm;

        private Rodape(LocalDateTime geradoEm) {
            this.geradoEm = geradoEm;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            try {
                BaseFont fonte = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI,
                        BaseFont.NOT_EMBEDDED);
                PdfContentByte canvas = writer.getDirectContent();
                canvas.beginText();
                canvas.setFontAndSize(fonte, 7.5f);
                canvas.setColorFill(CINZA_TEXTO);
                canvas.showTextAligned(Element.ALIGN_CENTER,
                        "Documento gerado automaticamente - " + geradoEm.format(DATA_HORA),
                        document.getPageSize().getWidth() / 2, 28, 0);
                canvas.endText();
            } catch (Exception ignorada) {
                // O rodapé é informativo; não deve impedir a emissão do relatório.
            }
        }
    }
}
