package br.ueg.sgo.service;

import br.ueg.sgo.service.GastoService;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.service.PagamentoService;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.TipoPagamento;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Exportação em CSV compatível com Excel (BOM UTF-8, separador ";" e vírgula
 * decimal), usada para gastos e pagamentos.
 */
@Service
public class ExportacaoService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String BOM = "\uFEFF";

    private final GastoService gastos;
    private final PagamentoService pagamentos;

    public ExportacaoService(GastoService gastos, PagamentoService pagamentos) {
        this.gastos = gastos;
        this.pagamentos = pagamentos;
    }

    public record ArquivoCsv(String nome, String conteudo) {
        public byte[] bytes() {
            return conteudo.getBytes(StandardCharsets.UTF_8);
        }
    }

    public ArquivoCsv gastos(Sessao sessao, Long obraId, CategoriaGasto categoria,
                             LocalDate inicio, LocalDate fim) {
        GastoService.ListaGastos lista = gastos.listar(sessao, obraId, categoria, inicio, fim);

        StringBuilder csv = new StringBuilder(BOM);
        linha(csv, "Data", "Obra", "Categoria", "Descrição", "Valor (R$)");
        for (Gasto gasto : lista.itens()) {
            linha(csv, DATA.format(gasto.getData()), gasto.getObra().getNome(),
                    gasto.getCategoria().name(), gasto.getDescricao(), numero(gasto.getValor()));
        }
        linha(csv, "Total", "", "", "", numero(lista.total()));
        return new ArquivoCsv("gastos.csv", csv.toString());
    }

    public ArquivoCsv pagamentos(Sessao sessao, TipoPagamento tipo, StatusPagamento status,
                                 Long obraId, LocalDate inicio, LocalDate fim) {
        var lista = pagamentos.listar(sessao, tipo, status, obraId, inicio, fim);

        StringBuilder csv = new StringBuilder(BOM);
        linha(csv, "Início", "Fim", "Tipo", "Favorecido", "Valor (R$)", "Data", "Status", "Chave PIX");
        for (PagamentoService.PagamentoView pagamento : lista) {
            linha(csv,
                    pagamento.periodoInicio() == null ? "" : DATA.format(pagamento.periodoInicio()),
                    pagamento.periodoFim() == null ? "" : DATA.format(pagamento.periodoFim()),
                    pagamento.tipo().name(), pagamento.favorecido(), numero(pagamento.valor()),
                    DATA.format(pagamento.pagoEm() != null ? pagamento.pagoEm() : pagamento.criadoEm()),
                    pagamento.status().name(), pagamento.chavePix() == null ? "" : pagamento.chavePix());
        }
        return new ArquivoCsv("pagamentos.csv", csv.toString());
    }

    private void linha(StringBuilder csv, String... campos) {
        for (int i = 0; i < campos.length; i++) {
            if (i > 0) {
                csv.append(';');
            }
            csv.append(campo(campos[i]));
        }
        csv.append("\r\n");
    }

    private String campo(String valor) {
        if (valor == null) {
            return "";
        }
        if (valor.contains(";") || valor.contains("\"") || valor.contains("\n") || valor.contains("\r")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }

    private String numero(BigDecimal valor) {
        return String.format(Locale.forLanguageTag("pt-BR"), "%.2f", valor == null ? BigDecimal.ZERO : valor);
    }
}
