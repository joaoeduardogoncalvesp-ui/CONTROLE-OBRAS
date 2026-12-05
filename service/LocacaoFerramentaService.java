package br.ueg.sgo.service;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.LocacaoFerramenta;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.OrigemGasto;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.RecorrenciaLocacao;
import br.ueg.sgo.model.StatusLocacao;
import br.ueg.sgo.repository.FornecedorRepository;
import br.ueg.sgo.repository.GastoRepository;
import br.ueg.sgo.repository.LocacaoFerramentaRepository;
import br.ueg.sgo.repository.ObraRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class LocacaoFerramentaService {

    private static final int DESCRICAO_MAX = 200;
    private static final int UNIDADE_MAX = 20;
    private static final int VENCIMENTOS_FUTUROS = 6;

    private final LocacaoFerramentaRepository locacoes;
    private final ObraRepository obras;
    private final FornecedorRepository fornecedores;
    private final GastoRepository gastos;
    private final OrdemService ordens;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;

    public LocacaoFerramentaService(LocacaoFerramentaRepository locacoes,
                                    ObraRepository obras,
                                    FornecedorRepository fornecedores,
                                    GastoRepository gastos,
                                    OrdemService ordens,
                                    AcessoService acesso,
                                    AuditoriaService auditoria) {
        this.locacoes = locacoes;
        this.obras = obras;
        this.fornecedores = fornecedores;
        this.gastos = gastos;
        this.ordens = ordens;
        this.acesso = acesso;
        this.auditoria = auditoria;
    }

    public record LocacaoView(Long id, Long fornecedorId, String fornecedorNome,
                              String descricao, BigDecimal quantidade, String unidade,
                              BigDecimal valor, RecorrenciaLocacao recorrencia,
                              StatusLocacao status, LocalDate dataInicio, LocalDate dataVencimento,
                              String criadoEm) {
    }

    @Transactional(readOnly = true)
    public List<LocacaoView> listar(Sessao sessao, Long obraId) {
        if (obraId == null) {
            throw new RegraNegocioException("obra é obrigatória");
        }
        acesso.exigirObra(sessao, obraId);
        return locacoes.findByObraIdOrderByDataInicioDescIdDesc(obraId).stream()
                .map(this::view)
                .toList();
    }

    @Transactional
    public LocacaoView criar(Sessao sessao, Long obraId, Long fornecedorId, String descricao,
                             BigDecimal quantidade, String unidade, BigDecimal valor,
                             RecorrenciaLocacao recorrencia,
                             LocalDate dataInicio, LocalDate dataVencimento) {
        exigirPerfil(sessao);
        Obra obra = buscarObraAutorizada(sessao, obraId);
        Fornecedor fornecedor = buscarFornecedor(fornecedorId);
        DadosNormalizados dados = normalizar(descricao, quantidade, unidade, valor,
                recorrencia, dataInicio, dataVencimento);

        LocacaoFerramenta locacao = new LocacaoFerramenta();
        locacao.setObra(obra);
        locacao.setFornecedor(fornecedor);
        preencher(locacao, dados);
        LocacaoFerramenta salva = locacoes.save(locacao);
        auditoria.registrar("LOCACAO_FERRAMENTA", salva.getId(), "criado",
                null, salva.getDescricao(), sessao.usuarioId());
        return view(salva);
    }

    @Transactional
    public LocacaoView atualizar(Sessao sessao, Long id, Long obraId, Long fornecedorId,
                                 String descricao, BigDecimal quantidade, String unidade,
                                 BigDecimal valor, RecorrenciaLocacao recorrencia,
                                 LocalDate dataInicio, LocalDate dataVencimento) {
        exigirPerfil(sessao);
        LocacaoFerramenta locacao = locacoes.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("locação não encontrada"));
        acesso.exigirObra(sessao, locacao.getObra().getId());
        if (locacao.getStatus() == StatusLocacao.ENVIADA_PAGAMENTO) {
            throw new RegraNegocioException(
                    "locação enviada para pagamento não pode ser editada");
        }
        Obra obra = buscarObraAutorizada(sessao, obraId);
        Fornecedor fornecedor = buscarFornecedor(fornecedorId);
        DadosNormalizados dados = normalizar(descricao, quantidade, unidade, valor,
                recorrencia, dataInicio, dataVencimento);

        String anterior = locacao.getDescricao();
        locacao.setObra(obra);
        locacao.setFornecedor(fornecedor);
        preencher(locacao, dados);
        LocacaoFerramenta salva = locacoes.save(locacao);
        if (salva.getStatus() == StatusLocacao.PAGO) {
            sincronizarGasto(salva);
        }
        auditoria.registrar("LOCACAO_FERRAMENTA", id, "alterado",
                anterior, salva.getDescricao(), sessao.usuarioId());
        return view(salva);
    }

    @Transactional
    public void excluir(Sessao sessao, Long id) {
        exigirPerfil(sessao);
        LocacaoFerramenta locacao = locacoes.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("locação não encontrada"));
        acesso.exigirObra(sessao, locacao.getObra().getId());
        if (locacao.getStatus() == StatusLocacao.ENVIADA_PAGAMENTO) {
            throw new RegraNegocioException(
                    "cancele a solicitação de pagamento antes de excluir a locação");
        }
        locacoes.findByLocacaoAnteriorId(id).ifPresent(proxima -> {
            if (proxima.getStatus() != StatusLocacao.PENDENTE) {
                throw new RegraNegocioException(
                        "existe locação posterior paga ou encerrada vinculada a esta locação");
            }
            removerGasto(proxima.getId());
            locacoes.delete(proxima);
        });
        locacoes.flush();
        removerGasto(id);
        locacoes.delete(locacao);
        auditoria.registrar("LOCACAO_FERRAMENTA", id, "exclusao",
                locacao.getDescricao(), null, sessao.usuarioId());
    }

    @Transactional
    public LocacaoView atualizarStatus(Sessao sessao, Long id, StatusLocacao status) {
        exigirPerfil(sessao);
        if (status == null) {
            throw new RegraNegocioException("status é obrigatório");
        }
        LocacaoFerramenta locacao = locacoes.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("locação não encontrada"));
        acesso.exigirObra(sessao, locacao.getObra().getId());
        StatusLocacao anterior = locacao.getStatus();
        if (anterior == StatusLocacao.ENCERRADA) {
            throw new RegraNegocioException("locação encerrada não pode ser alterada");
        }
        if (status == StatusLocacao.ENCERRADA) {
            throw new RegraNegocioException("use a ação de encerrar locação");
        }
        if (status == StatusLocacao.ENVIADA_PAGAMENTO) {
            throw new RegraNegocioException("use a ação de enviar para pagamento");
        }
        if (anterior == status) {
            return view(locacao);
        }
        locacao.setStatus(status);
        if (status == StatusLocacao.PAGO) {
            sincronizarGasto(locacao);
            gerarProxima(locacao, sessao);
        } else {
            removerGasto(id);
            removerProximaPendente(locacao);
        }
        LocacaoFerramenta salva = locacoes.save(locacao);
        auditoria.registrar("LOCACAO_FERRAMENTA", id, "status",
                anterior, status, sessao.usuarioId());
        return view(salva);
    }

    @Transactional
    public LocacaoView encerrar(Sessao sessao, Long id) {
        exigirPerfil(sessao);
        LocacaoFerramenta locacao = locacoes.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("locação não encontrada"));
        acesso.exigirObra(sessao, locacao.getObra().getId());
        if (locacao.getStatus() == StatusLocacao.ENCERRADA) {
            return view(locacao);
        }
        if (locacao.getStatus() == StatusLocacao.PAGO) {
            throw new RegraNegocioException(
                    "locação já paga; o encerramento deve ser feito na locação pendente");
        }
        locacao.setStatus(StatusLocacao.ENCERRADA);
        sincronizarGasto(locacao);
        LocacaoFerramenta salva = locacoes.save(locacao);
        auditoria.registrar("LOCACAO_FERRAMENTA", id, "status",
                StatusLocacao.PENDENTE, StatusLocacao.ENCERRADA, sessao.usuarioId());
        return view(salva);
    }

    @Transactional
    public LocacaoView reabrir(Sessao sessao, Long id) {
        exigirPerfil(sessao);
        LocacaoFerramenta locacao = locacoes.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("locação não encontrada"));
        acesso.exigirObra(sessao, locacao.getObra().getId());
        if (locacao.getStatus() != StatusLocacao.ENCERRADA) {
            throw new RegraNegocioException("somente locação encerrada pode ser reaberta");
        }
        removerGasto(id);
        locacao.setStatus(StatusLocacao.PENDENTE);
        LocacaoFerramenta salva = locacoes.save(locacao);
        auditoria.registrar("LOCACAO_FERRAMENTA", id, "status",
                StatusLocacao.ENCERRADA, StatusLocacao.PENDENTE, sessao.usuarioId());
        return view(salva);
    }

    private void gerarProxima(LocacaoFerramenta locacao, Sessao sessao) {
        if (locacoes.findByLocacaoAnteriorId(locacao.getId()).isPresent()) {
            return;
        }
        LocacaoFerramenta proxima = new LocacaoFerramenta();
        proxima.setObra(locacao.getObra());
        proxima.setFornecedor(locacao.getFornecedor());
        proxima.setDescricao(locacao.getDescricao());
        proxima.setQuantidade(locacao.getQuantidade());
        proxima.setUnidade(locacao.getUnidade());
        proxima.setValor(locacao.getValor());
        proxima.setRecorrencia(locacao.getRecorrencia());
        proxima.setStatus(StatusLocacao.PENDENTE);
        proxima.setDataInicio(locacao.getDataVencimento());
        proxima.setDataVencimento(deslocar(locacao.getDataVencimento(),
                locacao.getRecorrencia(), 1));
        proxima.setLocacaoAnterior(locacao);
        LocacaoFerramenta salva = locacoes.save(proxima);
        auditoria.registrar("LOCACAO_FERRAMENTA", salva.getId(), "gerada",
                null, "vencimento " + salva.getDataVencimento(), sessao.usuarioId());
    }

    private void removerProximaPendente(LocacaoFerramenta locacao) {
        locacoes.findByLocacaoAnteriorId(locacao.getId()).ifPresent(proxima -> {
            if (proxima.getStatus() == StatusLocacao.PENDENTE) {
                removerGasto(proxima.getId());
                locacoes.delete(proxima);
                locacoes.flush();
            }
        });
    }

    @Transactional
    public LocacaoView enviarParaPagamento(Sessao sessao, Long id) {
        exigirPerfil(sessao);
        LocacaoFerramenta locacao = locacoes.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("locação não encontrada"));
        acesso.exigirObra(sessao, locacao.getObra().getId());
        if (locacao.getStatus() == StatusLocacao.ENVIADA_PAGAMENTO) {
            return view(locacao);
        }
        if (locacao.getStatus() != StatusLocacao.PENDENTE) {
            throw new RegraNegocioException(
                    "somente locação pendente pode ser enviada para pagamento");
        }
        OrdemCompra ordem = ordens.criarOrdemLocacao(sessao, locacao);
        locacao.setStatus(StatusLocacao.ENVIADA_PAGAMENTO);
        LocacaoFerramenta salva = locacoes.save(locacao);
        auditoria.registrar("LOCACAO_FERRAMENTA", id, "status",
                StatusLocacao.PENDENTE, StatusLocacao.ENVIADA_PAGAMENTO, sessao.usuarioId());
        auditoria.registrar("LOCACAO_FERRAMENTA", id, "solicitacao_pagamento",
                null, ordem.getNumero(), sessao.usuarioId());
        return view(salva);
    }

    @Transactional
    public Gasto registrarPagamento(Sessao sessao, Long locacaoId) {
        return registrarPagamento(sessao, locacaoId, null);
    }

    @Transactional
    public Gasto registrarPagamento(Sessao sessao, Long locacaoId, LocalDate dataPagamento) {
        LocacaoFerramenta locacao = locacoes.findById(locacaoId)
                .orElseThrow(() -> new NaoEncontradoException("locação não encontrada"));
        if (locacao.getStatus() == StatusLocacao.ENCERRADA) {
            throw new RegraNegocioException("locação encerrada não pode ser paga");
        }
        StatusLocacao anterior = locacao.getStatus();
        locacao.setStatus(StatusLocacao.PAGO);
        LocacaoFerramenta salva = locacoes.save(locacao);
        LocalDate data = dataPagamento == null ? LocalDate.now() : dataPagamento;
        Gasto gasto = sincronizarGasto(salva, data);
        gerarProxima(salva, sessao);
        if (anterior != StatusLocacao.PAGO) {
            auditoria.registrar("LOCACAO_FERRAMENTA", locacaoId, "status",
                    anterior, StatusLocacao.PAGO, sessao.usuarioId());
        }
        return gasto;
    }

    /**
     * Desfaz o pagamento de uma locação: remove o gasto gerado, exclui a próxima
     * locação pendente e devolve a locação para ENVIADA_PAGAMENTO, permitindo que
     * a solicitação seja aprovada e paga novamente.
     */
    @Transactional
    public void estornarPagamento(Sessao sessao, Long locacaoId) {
        LocacaoFerramenta locacao = locacoes.findById(locacaoId)
                .orElseThrow(() -> new NaoEncontradoException("locação não encontrada"));
        acesso.exigirObra(sessao, locacao.getObra().getId());
        if (locacao.getStatus() != StatusLocacao.PAGO) {
            return;
        }

        locacoes.findByLocacaoAnteriorId(locacaoId).ifPresent(proxima -> {
            if (proxima.getStatus() != StatusLocacao.PENDENTE) {
                throw new RegraNegocioException(
                        "existe locação posterior paga ou encerrada vinculada a esta locação");
            }
            removerGasto(proxima.getId());
            locacoes.delete(proxima);
        });
        locacoes.flush();

        removerGasto(locacaoId);
        gastos.flush();
        locacao.setStatus(StatusLocacao.ENVIADA_PAGAMENTO);
        locacoes.save(locacao);
        auditoria.registrar("LOCACAO_FERRAMENTA", locacaoId, "status",
                StatusLocacao.PAGO, StatusLocacao.ENVIADA_PAGAMENTO, sessao.usuarioId());
    }

    private Gasto sincronizarGasto(LocacaoFerramenta locacao) {
        return sincronizarGasto(locacao, LocalDate.now());
    }

    private Gasto sincronizarGasto(LocacaoFerramenta locacao, LocalDate data) {
        Gasto gasto = gastos.findFirstByOrigemTipoAndOrigemId(
                        OrigemGasto.LOCACAO, locacao.getId())
                .orElseGet(Gasto::new);
        if (gasto.getId() == null) {
            gasto.setOrigemTipo(OrigemGasto.LOCACAO);
            gasto.setOrigemId(locacao.getId());
            gasto.setData(data);
        }
        gasto.setObra(locacao.getObra());
        gasto.setFornecedorNome(locacao.getFornecedor().getNome());
        gasto.setCategoria(CategoriaGasto.LOCACAO);
        String descricao = "Locação - " + locacao.getDescricao();
        gasto.setDescricao(descricao.length() > 200 ? descricao.substring(0, 200) : descricao);
        gasto.setValor(locacao.getValor());
        return gastos.save(gasto);
    }

    private void removerGasto(Long locacaoId) {
        gastos.findFirstByOrigemTipoAndOrigemId(OrigemGasto.LOCACAO, locacaoId)
                .ifPresent(gastos::delete);
    }

    @Transactional(readOnly = true)
    public Obra buscarObra(Sessao sessao, Long obraId) {
        return buscarObraAutorizada(sessao, obraId);
    }

    private void exigirPerfil(Sessao sessao) {
        acesso.exigirAcao(sessao, Permissao.LOCACOES, Perfil.GESTOR, Perfil.FINANCEIRO,
                Perfil.ALMOXARIFADO, Perfil.ADMIN);
    }

    private Obra buscarObraAutorizada(Sessao sessao, Long obraId) {
        if (obraId == null) {
            throw new RegraNegocioException("obra é obrigatória");
        }
        acesso.exigirObra(sessao, obraId);
        return obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
    }

    private Fornecedor buscarFornecedor(Long fornecedorId) {
        if (fornecedorId == null) {
            throw new RegraNegocioException("fornecedor é obrigatório");
        }
        return fornecedores.findById(fornecedorId)
                .orElseThrow(() -> new NaoEncontradoException("fornecedor não encontrado"));
    }

    private record DadosNormalizados(String descricao, BigDecimal quantidade, String unidade,
                                     BigDecimal valor, RecorrenciaLocacao recorrencia,
                                     LocalDate dataInicio, LocalDate dataVencimento) {
    }

    private DadosNormalizados normalizar(String descricao, BigDecimal quantidade, String unidade,
                                         BigDecimal valor, RecorrenciaLocacao recorrencia,
                                 LocalDate dataInicio, LocalDate dataVencimento) {
        if (descricao == null || descricao.isBlank()) {
            throw new RegraNegocioException("descrição do equipamento é obrigatória");
        }
        String descricaoLimpa = descricao.trim();
        if (descricaoLimpa.length() > DESCRICAO_MAX) {
            throw new RegraNegocioException("descrição do equipamento deve ter no máximo "
                    + DESCRICAO_MAX + " caracteres");
        }
        if (quantidade == null || quantidade.signum() <= 0) {
            throw new RegraNegocioException("quantidade deve ser maior que zero");
        }
        String unidadeLimpa = unidade == null || unidade.isBlank() ? "UN" : unidade.trim();
        if (unidadeLimpa.length() > UNIDADE_MAX) {
            throw new RegraNegocioException("unidade deve ter no máximo " + UNIDADE_MAX + " caracteres");
        }
        if (valor == null || valor.signum() <= 0) {
            throw new RegraNegocioException("valor da locação deve ser maior que zero");
        }
        if (recorrencia == null) {
            throw new RegraNegocioException("recorrência do vencimento é obrigatória");
        }
        if (dataInicio == null) {
            throw new RegraNegocioException("data de início é obrigatória");
        }
        if (dataVencimento == null) {
            throw new RegraNegocioException("data de vencimento é obrigatória");
        }
        if (dataVencimento.isBefore(dataInicio)) {
            throw new RegraNegocioException("data de vencimento não pode ser anterior à data de início");
        }
        return new DadosNormalizados(descricaoLimpa,
                quantidade.setScale(2, RoundingMode.HALF_UP), unidadeLimpa,
                valor.setScale(2, RoundingMode.HALF_UP), recorrencia, dataInicio, dataVencimento);
    }

    private void preencher(LocacaoFerramenta locacao, DadosNormalizados dados) {
        locacao.setDescricao(dados.descricao());
        locacao.setQuantidade(dados.quantidade());
        locacao.setUnidade(dados.unidade());
        locacao.setValor(dados.valor());
        locacao.setRecorrencia(dados.recorrencia());
        locacao.setDataInicio(dados.dataInicio());
        locacao.setDataVencimento(dados.dataVencimento());
    }

    private LocacaoView view(LocacaoFerramenta locacao) {
        return new LocacaoView(locacao.getId(), locacao.getFornecedor().getId(),
                locacao.getFornecedor().getNome(), locacao.getDescricao(),
                locacao.getQuantidade(), locacao.getUnidade(), locacao.getValor(),
                locacao.getRecorrencia(), locacao.getStatus(),
                locacao.getDataInicio(), locacao.getDataVencimento(),
                locacao.getCriadoEm() == null
                        ? null
                        : locacao.getCriadoEm().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
    }

    private LocalDate deslocar(LocalDate base, RecorrenciaLocacao recorrencia, int ocorrencias) {
        return switch (recorrencia) {
            case DIARIA -> base.plusDays(ocorrencias);
            case SEMANAL -> base.plusWeeks(ocorrencias);
            case QUINZENAL -> base.plusDays(15L * ocorrencias);
            case MENSAL -> base.plusMonths(ocorrencias);
        };
    }
}
