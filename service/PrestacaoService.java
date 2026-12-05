package br.ueg.sgo.service;

import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.service.AcessoService;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Auditoria;
import br.ueg.sgo.model.Diaria;
import br.ueg.sgo.model.Ferramenta;
import br.ueg.sgo.model.FerramentaObra;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.PedidoItem;
import br.ueg.sgo.model.PedidoOrcamento;
import br.ueg.sgo.model.Prestacao;
import br.ueg.sgo.model.PrestacaoLancamento;
import br.ueg.sgo.model.Sequencia;
import br.ueg.sgo.model.SessaoAtiva;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.CategoriaDespesa;
import br.ueg.sgo.model.StatusPrestacao;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.OrigemGasto;
import br.ueg.sgo.model.DestinatarioTipo;
import br.ueg.sgo.model.StatusPedido;
import br.ueg.sgo.model.OrigemPagamento;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.TipoPagamento;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.StatusDiaria;
import br.ueg.sgo.model.StatusOrdem;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.model.TipoDocumento;
import br.ueg.sgo.repository.GastoRepository;
import br.ueg.sgo.repository.LancamentoRepository;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.repository.PrestacaoRepository;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service
public class PrestacaoService {

    private final PrestacaoRepository prestacoes;
    private final LancamentoRepository lancamentos;
    private final GastoRepository gastos;
    private final ObraRepository obras;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;

    public PrestacaoService(PrestacaoRepository prestacoes,
                            LancamentoRepository lancamentos,
                            GastoRepository gastos,
                            ObraRepository obras,
                            AcessoService acesso,
                            AuditoriaService auditoria) {
        this.prestacoes = prestacoes;
        this.lancamentos = lancamentos;
        this.gastos = gastos;
        this.obras = obras;
        this.acesso = acesso;
        this.auditoria = auditoria;
    }

    public record Resumo(Long prestacaoId, BigDecimal recebido, BigDecimal despesas,
                         BigDecimal saldo, @JsonIgnore String rotuloSaldo) {
    }

    @Transactional
    public Prestacao abrir(Sessao sessao, Long obraId, String titulo, LocalDate dataAbertura, BigDecimal valorRecebido) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);
        acesso.exigirObra(sessao, obraId);

        if (titulo == null || titulo.isBlank()) {
            throw new RegraNegocioException("título é obrigatório");
        }
        if (dataAbertura == null) {
            throw new RegraNegocioException("data de abertura é obrigatória");
        }
        if (valorRecebido == null) {
            valorRecebido = BigDecimal.ZERO;
        }
        if (valorRecebido.signum() < 0) {
            throw new RegraNegocioException("valor recebido inválido");
        }

        Obra obra = obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));

        Prestacao prestacao = new Prestacao();
        prestacao.setObra(obra);
        prestacao.setTitulo(titulo.trim());
        prestacao.setDataAbertura(dataAbertura);
        prestacao.setValorRecebido(valorRecebido);
        prestacao.setStatus(StatusPrestacao.ABERTA);
        prestacao.setCriadoPor(sessao.usuarioId());
        Prestacao salva = prestacoes.save(prestacao);
        auditoria.registrar("PRESTACAO", salva.getId(), "criado",
                null, StatusPrestacao.ABERTA, sessao.usuarioId());
        return salva;
    }

    @Transactional
    public Prestacao atualizar(Sessao sessao, Long prestacaoId, String titulo,
                               LocalDate dataAbertura, BigDecimal valorRecebido) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        if (prestacao.getStatus() != StatusPrestacao.ABERTA) {
            throw new RegraNegocioException("prestação fechada não aceita alterações");
        }
        if (titulo == null || titulo.isBlank()) {
            throw new RegraNegocioException("título é obrigatório");
        }
        if (dataAbertura == null) {
            throw new RegraNegocioException("data de abertura é obrigatória");
        }
        if (valorRecebido == null) {
            valorRecebido = BigDecimal.ZERO;
        }
        if (valorRecebido.signum() < 0) {
            throw new RegraNegocioException("valor recebido inválido");
        }

        String tituloFinal = titulo.trim();
        if (!tituloFinal.equals(prestacao.getTitulo())) {
            auditoria.registrar("PRESTACAO", prestacaoId, "titulo",
                    prestacao.getTitulo(), tituloFinal, sessao.usuarioId());
            prestacao.setTitulo(tituloFinal);
        }
        if (!dataAbertura.equals(prestacao.getDataAbertura())) {
            auditoria.registrar("PRESTACAO", prestacaoId, "dataAbertura",
                    prestacao.getDataAbertura(), dataAbertura, sessao.usuarioId());
            prestacao.setDataAbertura(dataAbertura);
        }
        if (valorRecebido.compareTo(prestacao.getValorRecebido()) != 0) {
            auditoria.registrar("PRESTACAO", prestacaoId, "valorRecebido",
                    prestacao.getValorRecebido(), valorRecebido, sessao.usuarioId());
            prestacao.setValorRecebido(valorRecebido);
        }
        return prestacoes.save(prestacao);
    }

    @Transactional
    public PrestacaoLancamento lancar(Sessao sessao, Long prestacaoId, String descricao, LocalDate data,
                                      BigDecimal valor, CategoriaDespesa categoria, String anexoCaminho,
                                      Long prestacaoAlimentacaoId) {
        return lancar(sessao, prestacaoId, descricao, data, valor, categoria, null,
                anexoCaminho, prestacaoAlimentacaoId);
    }

    @Transactional
    public PrestacaoLancamento lancar(Sessao sessao, Long prestacaoId, String descricao, LocalDate data,
                                      BigDecimal valor, CategoriaDespesa categoria, String categoriaNome,
                                      String anexoCaminho, Long prestacaoAlimentacaoId) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        if (prestacao.getStatus() != StatusPrestacao.ABERTA) {
            throw new RegraNegocioException("prestação fechada não aceita lançamentos");
        }
        if (descricao == null || descricao.isBlank()) {
            throw new RegraNegocioException("descrição é obrigatória");
        }
        if (valor == null || valor.signum() <= 0) {
            throw new RegraNegocioException("valor da despesa deve ser maior que zero");
        }
        if (data == null) {
            throw new RegraNegocioException("data é obrigatória");
        }
        if (data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("a data da despesa não pode ser futura");
        }
        String categoriaPersonalizada = categoriaNome == null || categoriaNome.isBlank()
                ? null
                : categoriaNome.trim();
        if (categoria == null && categoriaPersonalizada == null) {
            throw new RegraNegocioException("categoria é obrigatória");
        }
        if (categoria == null) {
            categoria = CategoriaDespesa.OUTRO;
        }

        if (categoria == CategoriaDespesa.ALIMENTACAO
                && prestacaoAlimentacaoId != null
                && !prestacaoAlimentacaoId.equals(prestacaoId)) {
            Prestacao destino = prestacoes.findById(prestacaoAlimentacaoId)
                    .orElseThrow(() -> new NaoEncontradoException("prestação de destino não encontrada"));
            if (destino.getStatus() != StatusPrestacao.ABERTA) {
                throw new RegraNegocioException("prestação de destino está fechada");
            }
            if (!destino.getObra().getId().equals(prestacao.getObra().getId())) {
                throw new RegraNegocioException("a prestação de destino deve ser da mesma obra");
            }
            prestacao = destino;
        }

        PrestacaoLancamento lancamento = new PrestacaoLancamento();
        lancamento.setPrestacao(prestacao);
        lancamento.setNumero(lancamentos.ultimoNumero(prestacao.getId()) + 1);
        lancamento.setDescricao(descricao.trim());
        lancamento.setData(data);
        lancamento.setValor(valor);
        lancamento.setCategoria(categoria);
        lancamento.setCategoriaNome(categoriaPersonalizada);
        lancamento.setAnexoCaminho(anexoCaminho);
        PrestacaoLancamento salvo = lancamentos.save(lancamento);
        auditoria.registrar("PRESTACAO", prestacao.getId(), "lancamento",
                null, salvo.getNumero() + " - " + salvo.getDescricao(), sessao.usuarioId());
        return salvo;
    }

    @Transactional
    public PrestacaoLancamento atualizarLancamento(Sessao sessao, Long prestacaoId, int numero,
                                                   String descricao, LocalDate data, BigDecimal valor,
                                                   CategoriaDespesa categoria, String categoriaNome) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        if (prestacao.getStatus() != StatusPrestacao.ABERTA) {
            throw new RegraNegocioException("prestação fechada não aceita alterações");
        }
        PrestacaoLancamento lancamento = lancamentos.findByPrestacaoIdAndNumero(prestacaoId, numero)
                .orElseThrow(() -> new NaoEncontradoException("lançamento não encontrado"));

        if (descricao == null || descricao.isBlank()) {
            throw new RegraNegocioException("descrição é obrigatória");
        }
        if (valor == null || valor.signum() <= 0) {
            throw new RegraNegocioException("valor da despesa deve ser maior que zero");
        }
        if (data == null) {
            throw new RegraNegocioException("data é obrigatória");
        }
        if (data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("a data da despesa não pode ser futura");
        }
        String categoriaPersonalizada = categoriaNome == null || categoriaNome.isBlank()
                ? null
                : categoriaNome.trim();
        if (categoria == null && categoriaPersonalizada == null) {
            throw new RegraNegocioException("categoria é obrigatória");
        }
        if (categoria == null) {
            categoria = CategoriaDespesa.OUTRO;
        }

        String descricaoAnterior = lancamento.getNumero() + " - " + lancamento.getDescricao();
        String descricaoFinal = lancamento.getNumero() + " - " + descricao.trim();
        if (!descricaoFinal.equals(descricaoAnterior)) {
            auditoria.registrar("PRESTACAO", prestacaoId, "lancamento",
                    descricaoAnterior, descricaoFinal, sessao.usuarioId());
        }
        lancamento.setDescricao(descricao.trim());
        lancamento.setData(data);
        lancamento.setValor(valor);
        lancamento.setCategoria(categoria);
        lancamento.setCategoriaNome(categoriaPersonalizada);
        return lancamentos.save(lancamento);
    }

    @Transactional
    public void excluir(Sessao sessao, Long prestacaoId, int numero) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        if (prestacao.getStatus() != StatusPrestacao.ABERTA) {
            throw new RegraNegocioException("prestação fechada não aceita exclusões");
        }

        PrestacaoLancamento alvo = lancamentos.findByPrestacaoIdAndNumero(prestacaoId, numero)
                .orElseThrow(() -> new NaoEncontradoException("lançamento não encontrado"));
        String removido = alvo.getNumero() + " - " + alvo.getDescricao();
        prestacao.getLancamentos().removeIf(l -> l.getId().equals(alvo.getId()));
        lancamentos.delete(alvo);
        lancamentos.flush();

        List<PrestacaoLancamento> restantes = prestacao.getLancamentos().stream()
                .sorted(Comparator.comparingInt(PrestacaoLancamento::getNumero))
                .toList();

        // Duas passadas: primeiro desloca para números negativos (sem colidir com a
        // constraint única), depois grava a sequência final 1..n.
        int provisorio = -1;
        for (PrestacaoLancamento lancamento : restantes) {
            lancamento.setNumero(provisorio--);
            lancamentos.save(lancamento);
        }
        lancamentos.flush();

        int sequencial = 1;
        for (PrestacaoLancamento lancamento : restantes) {
            lancamento.setNumero(sequencial++);
            lancamentos.save(lancamento);
        }
        lancamentos.flush();
        auditoria.registrar("PRESTACAO", prestacaoId, "lancamento",
                removido, "excluído", sessao.usuarioId());
    }

    @Transactional
    public void excluirPrestacao(Sessao sessao, Long prestacaoId) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        // Ao excluir a prestação, os gastos já gerados por ela devem sair junto,
        // caso contrário ficariam órfãos nas telas de gastos/relatórios.
        for (PrestacaoLancamento lancamento : prestacao.getLancamentos()) {
            for (Gasto gasto : gastos.findByOrigemTipoAndOrigemId(
                    OrigemGasto.LANCAMENTO, lancamento.getId())) {
                auditoria.registrar("GASTO", gasto.getId(), "exclusao",
                        gasto.getValor(), null, sessao.usuarioId());
                gastos.delete(gasto);
            }
        }
        gastos.flush();

        auditoria.registrar("PRESTACAO", prestacaoId, "exclusao",
                prestacao.getTitulo(), null, sessao.usuarioId());
        prestacoes.delete(prestacao);
        prestacoes.flush();
    }

    @Transactional(readOnly = true)
    public Resumo resumo(Sessao sessao, Long prestacaoId) {
        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());
        return montarResumo(prestacao);
    }

    @Transactional(readOnly = true)
    public Prestacao buscar(Sessao sessao, Long prestacaoId) {
        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());
        return prestacao;
    }

    @Transactional(readOnly = true)
    public PrestacaoLancamento buscarLancamento(Sessao sessao, Long prestacaoId, int numero) {
        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());
        return lancamentos.findByPrestacaoIdAndNumero(prestacaoId, numero)
                .orElseThrow(() -> new NaoEncontradoException("lançamento não encontrado"));
    }

    @Transactional(readOnly = true)
    public List<Prestacao> listar(Sessao sessao, Long obraId) {
        if (obraId != null) {
            acesso.exigirObra(sessao, obraId);
        }
        return prestacoes.findAll().stream()
                .filter(p -> (obraId == null || p.getObra().getId().equals(obraId)))
                .filter(p -> sessao.temObra(p.getObra().getId()))
                .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                .toList();
    }

    @Transactional
    public PrestacaoLancamento anexar(Sessao sessao, Long prestacaoId, int numero, String caminho) {
        return anexar(sessao, prestacaoId, numero, caminho, null, null);
    }

    @Transactional
    public PrestacaoLancamento anexar(Sessao sessao, Long prestacaoId, int numero, String caminho,
                                      String tipo, Long tamanho) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        if (prestacao.getStatus() != StatusPrestacao.ABERTA) {
            throw new RegraNegocioException("prestação fechada não aceita anexos");
        }
        PrestacaoLancamento lancamento = lancamentos.findByPrestacaoIdAndNumero(prestacaoId, numero)
                .orElseThrow(() -> new NaoEncontradoException("lançamento não encontrado"));
        String anterior = lancamento.getAnexoCaminho();
        lancamento.setAnexoCaminho(caminho);
        lancamento.setAnexoTipo(tipo);
        lancamento.setAnexoTamanho(tamanho);
        PrestacaoLancamento salvo = lancamentos.save(lancamento);
        auditoria.registrar("PRESTACAO", prestacaoId, "anexo", anterior, caminho, sessao.usuarioId());
        return salvo;
    }

    @Transactional
    public PrestacaoLancamento removerAnexo(Sessao sessao, Long prestacaoId, int numero) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        if (prestacao.getStatus() != StatusPrestacao.ABERTA) {
            throw new RegraNegocioException("prestação fechada não permite remover anexo");
        }
        PrestacaoLancamento lancamento = lancamentos.findByPrestacaoIdAndNumero(prestacaoId, numero)
                .orElseThrow(() -> new NaoEncontradoException("lançamento não encontrado"));
        String anterior = lancamento.getAnexoCaminho();
        lancamento.setAnexoCaminho(null);
        lancamento.setAnexoTipo(null);
        lancamento.setAnexoTamanho(null);
        PrestacaoLancamento salvo = lancamentos.save(lancamento);
        auditoria.registrar("PRESTACAO", prestacaoId, "anexo", anterior, null, sessao.usuarioId());
        return salvo;
    }

    @Transactional
    public Resumo fechar(Sessao sessao, Long prestacaoId) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        if (prestacao.getStatus() != StatusPrestacao.ABERTA) {
            throw new RegraNegocioException("prestação já fechada");
        }

        for (PrestacaoLancamento lancamento : prestacao.getLancamentos()) {
            Gasto gasto = new Gasto();
            gasto.setObra(prestacao.getObra());
            gasto.setCategoria(CategoriaGasto.valueOf(lancamento.getCategoria().name()));
            gasto.setDescricao(lancamento.getDescricao());
            gasto.setValor(lancamento.getValor());
            gasto.setData(lancamento.getData());
            gasto.setOrigemTipo(OrigemGasto.LANCAMENTO);
            gasto.setOrigemId(lancamento.getId());
            gastos.save(gasto);
        }

        prestacao.setStatus(StatusPrestacao.FECHADA);
        prestacoes.save(prestacao);

        auditoria.registrar("PRESTACAO", prestacaoId, "status",
                StatusPrestacao.ABERTA, StatusPrestacao.FECHADA, sessao.usuarioId());
        return montarResumo(prestacao);
    }

    @Transactional
    public Prestacao reabrir(Sessao sessao, Long prestacaoId) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.FINANCEIRO, Perfil.ADMIN);

        Prestacao prestacao = prestacoes.findById(prestacaoId)
                .orElseThrow(() -> new NaoEncontradoException("prestação não encontrada"));
        acesso.exigirObra(sessao, prestacao.getObra().getId());

        if (prestacao.getStatus() != StatusPrestacao.FECHADA) {
            throw new RegraNegocioException("prestação não está fechada");
        }

        for (PrestacaoLancamento lancamento : prestacao.getLancamentos()) {
            for (Gasto gasto : gastos.findByOrigemTipoAndOrigemId(
                    OrigemGasto.LANCAMENTO, lancamento.getId())) {
                auditoria.registrar("GASTO", gasto.getId(), "exclusao",
                        gasto.getValor(), null, sessao.usuarioId());
                gastos.delete(gasto);
            }
        }
        gastos.flush();

        prestacao.setStatus(StatusPrestacao.ABERTA);
        prestacoes.save(prestacao);
        auditoria.registrar("PRESTACAO", prestacaoId, "status",
                StatusPrestacao.FECHADA, StatusPrestacao.ABERTA, sessao.usuarioId());
        return prestacao;
    }

    private Resumo montarResumo(Prestacao prestacao) {
        BigDecimal despesas = prestacao.totalDespesas();
        BigDecimal saldo = prestacao.saldo();
        String rotulo;
        if (saldo.signum() > 0) {
            rotulo = "SALDO DE CRÉDITO";
        } else if (saldo.signum() < 0) {
            rotulo = "SALDO A REEMBOLSAR";
        } else {
            rotulo = "SEM SALDO";
        }
        return new Resumo(prestacao.getId(), prestacao.getValorRecebido(), despesas, saldo, rotulo);
    }
}
