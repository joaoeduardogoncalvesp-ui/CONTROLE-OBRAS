package br.ueg.sgo.service;

import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.service.Pagina;
import br.ueg.sgo.service.Paginacao;
import br.ueg.sgo.service.AcessoService;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Diaria;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.OrigemGasto;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.StatusDiaria;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.model.TipoPagamento;
import br.ueg.sgo.repository.DiariaRepository;
import br.ueg.sgo.repository.FuncionarioRepository;
import br.ueg.sgo.repository.GastoRepository;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.repository.PagamentoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DiariaService {

    private static final List<StatusDiaria> STATUS_HISTORICO =
            List.of(StatusDiaria.FECHADA, StatusDiaria.PAGA);

    private final DiariaRepository diarias;
    private final FuncionarioRepository funcionarios;
    private final PagamentoRepository pagamentos;
    private final GastoRepository gastos;
    private final ObraRepository obras;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;

    public DiariaService(DiariaRepository diarias,
                         FuncionarioRepository funcionarios,
                         PagamentoRepository pagamentos,
                         GastoRepository gastos,
                         ObraRepository obras,
                         AcessoService acesso,
                         AuditoriaService auditoria) {
        this.diarias = diarias;
        this.funcionarios = funcionarios;
        this.pagamentos = pagamentos;
        this.gastos = gastos;
        this.obras = obras;
        this.acesso = acesso;
        this.auditoria = auditoria;
    }

    public record ResultadoLancamento(Diaria diaria, boolean avisoDuplicidade) {
    }

    public record ResultadoLancamentoTodos(List<Diaria> diarias, int duplicadas, int semValor) {
    }

    @Transactional
    public ResultadoLancamento lancar(Sessao sessao, Long funcionarioId, LocalDate data,
                                      BigDecimal valor, BigDecimal adicional, String observacao) {
        acesso.exigirAcao(sessao, Permissao.DIARIAS, Perfil.GESTOR, Perfil.ADMIN);

        Funcionario funcionario = funcionarios.findById(funcionarioId)
                .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
        if (funcionario.getStatus() != StatusUsuario.ATIVO) {
            throw new RegraNegocioException("funcionário inativo não recebe diária");
        }
        acesso.exigirObra(sessao, funcionario.getObra().getId());

        validarData(data);

        boolean duplicada = diarias.existsByFuncionarioIdAndData(funcionarioId, data);
        Diaria diaria = criarDiaria(sessao, funcionario, data, valor, adicional, observacao);

        return new ResultadoLancamento(diaria, duplicada);
    }

    @Transactional
    public ResultadoLancamentoTodos lancarParaTodos(Sessao sessao, Long obraId, LocalDate data,
                                                    BigDecimal valor, BigDecimal adicional,
                                                    String observacao) {
        acesso.exigirAcao(sessao, Permissao.DIARIAS, Perfil.GESTOR, Perfil.ADMIN);
        Long alvo = obraId != null ? obraId : sessao.obraAtual();
        if (alvo == null) {
            throw new RegraNegocioException("obra é obrigatória");
        }
        acesso.exigirObra(sessao, alvo);

        validarData(data);
        if (valor != null && valor.signum() <= 0) {
            throw new RegraNegocioException("valor da diária deve ser maior que zero");
        }
        BigDecimal adicionalFinal = adicional != null ? adicional : BigDecimal.ZERO;
        if (adicionalFinal.signum() < 0) {
            throw new RegraNegocioException("adicional não pode ser negativo");
        }

        List<Funcionario> ativos = funcionarios.findByObraIdAndStatusOrderByIdAsc(alvo, StatusUsuario.ATIVO);
        if (ativos.isEmpty()) {
            throw new RegraNegocioException("não há funcionários ativos na obra");
        }

        List<Diaria> criadas = new ArrayList<>();
        int duplicadas = 0;
        int semValor = 0;
        for (Funcionario funcionario : ativos) {
            if (diarias.existsByFuncionarioIdAndData(funcionario.getId(), data)) {
                duplicadas++;
                continue;
            }
            if (valor == null && (funcionario.getValorDiaria() == null
                    || funcionario.getValorDiaria().signum() <= 0)) {
                semValor++;
                continue;
            }
            criadas.add(criarDiaria(sessao, funcionario, data, valor, adicionalFinal, observacao));
        }

        if (criadas.isEmpty()) {
            throw new RegraNegocioException(
                    "nenhuma diária foi lançada: todas já existem ou os funcionários não têm valor padrão");
        }
        return new ResultadoLancamentoTodos(criadas, duplicadas, semValor);
    }

    private void validarData(LocalDate data) {
        if (data == null) {
            throw new RegraNegocioException("data é obrigatória");
        }
        if (data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("a data da diária não pode ser futura");
        }
    }

    private Diaria criarDiaria(Sessao sessao, Funcionario funcionario, LocalDate data,
                               BigDecimal valor, BigDecimal adicional, String observacao) {
        BigDecimal valorFinal = valor != null ? valor : funcionario.getValorDiaria();
        if (valorFinal == null) {
            throw new RegraNegocioException("funcionário sem valor de diária cadastrado");
        }
        if (valorFinal.signum() <= 0) {
            throw new RegraNegocioException("valor da diária deve ser maior que zero");
        }
        BigDecimal adicionalFinal = adicional != null ? adicional : BigDecimal.ZERO;
        if (adicionalFinal.signum() < 0) {
            throw new RegraNegocioException("adicional não pode ser negativo");
        }

        Diaria diaria = new Diaria();
        diaria.setObra(funcionario.getObra());
        diaria.setFuncionario(funcionario);
        diaria.setData(data);
        diaria.setValor(valorFinal);
        diaria.setAdicional(adicionalFinal);
        diaria.setObservacao(observacao);
        diaria.setStatus(StatusDiaria.ABERTA);
        diarias.save(diaria);
        auditoria.registrar("DIARIA", diaria.getId(), "criado",
                null, StatusDiaria.ABERTA, sessao.usuarioId());
        return diaria;
    }

    @Transactional
    public Pagamento fechar(Sessao sessao, Long funcionarioId, LocalDate inicio, LocalDate fim) {
        acesso.exigirAcao(sessao, Permissao.DIARIAS, Perfil.FINANCEIRO, Perfil.ADMIN);

        Funcionario funcionario = funcionarios.findById(funcionarioId)
                .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
        acesso.exigirObra(sessao, funcionario.getObra().getId());

        validarPeriodo(inicio, fim);

        List<Diaria> abertas = diarias.findByFuncionarioIdAndStatusAndDataBetweenOrderByDataAsc(
                funcionarioId, StatusDiaria.ABERTA, inicio, fim);

        if (abertas.isEmpty()) {
            throw new RegraNegocioException("não há diárias abertas no período");
        }

        return fecharDiarias(sessao, funcionario, abertas);
    }

    @Transactional
    public List<Pagamento> fecharTodos(Sessao sessao, Long obraId, LocalDate inicio, LocalDate fim) {
        acesso.exigirAcao(sessao, Permissao.DIARIAS, Perfil.FINANCEIRO, Perfil.ADMIN);

        Long alvo = obraId != null ? obraId : sessao.obraAtual();
        if (alvo == null) {
            throw new RegraNegocioException("obra é obrigatória");
        }
        acesso.exigirObra(sessao, alvo);

        validarPeriodo(inicio, fim);

        List<Diaria> abertas = diarias.findByObraIdAndStatusAndDataBetweenOrderByFuncionarioIdAscDataAsc(
                alvo, StatusDiaria.ABERTA, inicio, fim);

        if (abertas.isEmpty()) {
            throw new RegraNegocioException("não há diárias abertas no período");
        }

        Map<Long, List<Diaria>> porFuncionario = new LinkedHashMap<>();
        for (Diaria diaria : abertas) {
            porFuncionario.computeIfAbsent(diaria.getFuncionario().getId(), id -> new ArrayList<>())
                    .add(diaria);
        }

        List<Pagamento> resultado = new ArrayList<>();
        for (List<Diaria> grupo : porFuncionario.values()) {
            resultado.add(fecharDiarias(sessao, grupo.getFirst().getFuncionario(), grupo));
        }
        return resultado;
    }

    private void validarPeriodo(LocalDate inicio, LocalDate fim) {
        if (inicio == null || fim == null) {
            throw new RegraNegocioException("data inicial e final são obrigatórias");
        }
        if (fim.isBefore(inicio)) {
            throw new RegraNegocioException("data final não pode ser anterior à inicial");
        }
    }

    private Pagamento fecharDiarias(Sessao sessao, Funcionario funcionario, List<Diaria> abertas) {
        BigDecimal total = abertas.stream()
                .map(Diaria::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Pagamento pagamento = new Pagamento();
        pagamento.setObra(funcionario.getObra());
        pagamento.setTipo(TipoPagamento.DIARIA);
        pagamento.setFavorecidoNome(funcionario.getNome());
        pagamento.setChavePix(funcionario.getChavePix());
        pagamento.setValor(total);
        pagamento.setPeriodoInicio(abertas.getFirst().getData());
        pagamento.setPeriodoFim(abertas.getLast().getData());
        pagamento.setStatus(StatusPagamento.PENDENTE);
        pagamento.setOrigemTipo("DIARIA");
        pagamento.setOrigemId(funcionario.getId());
        pagamentos.save(pagamento);

        for (Diaria diaria : abertas) {
            diaria.setStatus(StatusDiaria.FECHADA);
            diaria.setPagamento(pagamento);
            auditoria.registrar("DIARIA", diaria.getId(), "status",
                    StatusDiaria.ABERTA, StatusDiaria.FECHADA, sessao.usuarioId());
        }
        diarias.saveAll(abertas);
        auditoria.registrar("PAGAMENTO", pagamento.getId(), "criado",
                null, StatusPagamento.PENDENTE, sessao.usuarioId());

        return pagamento;
    }

    @Transactional
    public void excluir(Sessao sessao, Long diariaId) {
        acesso.exigirPerfil(sessao, Perfil.ADMIN);

        Diaria diaria = diarias.findById(diariaId)
                .orElseThrow(() -> new NaoEncontradoException("diária não encontrada"));
        acesso.exigirObra(sessao, diaria.getObra().getId());

        Pagamento pagamento = diaria.getPagamento();
        auditoria.registrar("DIARIA", diariaId, "exclusao",
                diaria.getStatus() + " - " + diaria.getData() + " - " + diaria.total(),
                null, sessao.usuarioId());
        diarias.delete(diaria);
        diarias.flush();

        if (pagamento != null) {
            atualizarPagamentoAposExclusao(sessao, pagamento.getId());
        }
    }

    /** Recalcula ou remove o pagamento/gasto após a exclusão de uma diária fechada ou paga. */
    private void atualizarPagamentoAposExclusao(Sessao sessao, Long pagamentoId) {
        Pagamento pagamento = pagamentos.findById(pagamentoId).orElse(null);
        if (pagamento == null) {
            return;
        }

        Gasto gasto = gastos.findFirstByOrigemTipoAndOrigemId(OrigemGasto.PAGAMENTO, pagamentoId)
                .orElse(null);
        List<Diaria> restantes = diarias.findByPagamentoIdOrderByDataAsc(pagamentoId);

        if (restantes.isEmpty()) {
            if (gasto != null) {
                auditoria.registrar("GASTO", gasto.getId(), "exclusao",
                        gasto.getValor(), null, sessao.usuarioId());
                gastos.delete(gasto);
            }
            StatusPagamento statusAnterior = pagamento.getStatus();
            pagamentos.delete(pagamento);
            pagamentos.flush();
            auditoria.registrar("PAGAMENTO", pagamentoId, "status",
                    statusAnterior, "REMOVIDO", sessao.usuarioId());
            return;
        }

        BigDecimal valorAnterior = pagamento.getValor();
        LocalDate inicioAnterior = pagamento.getPeriodoInicio();
        LocalDate fimAnterior = pagamento.getPeriodoFim();
        BigDecimal novoValor = restantes.stream()
                .map(Diaria::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        pagamento.setValor(novoValor);
        pagamento.setPeriodoInicio(restantes.getFirst().getData());
        pagamento.setPeriodoFim(restantes.getLast().getData());
        pagamentos.save(pagamento);

        auditoria.registrar("PAGAMENTO", pagamentoId, "valor",
                valorAnterior, novoValor, sessao.usuarioId());
        auditoria.registrar("PAGAMENTO", pagamentoId, "periodo",
                inicioAnterior + " a " + fimAnterior,
                pagamento.getPeriodoInicio() + " a " + pagamento.getPeriodoFim(),
                sessao.usuarioId());

        if (gasto != null) {
            BigDecimal valorGastoAnterior = gasto.getValor();
            gasto.setValor(novoValor);
            gastos.save(gasto);
            auditoria.registrar("GASTO", gasto.getId(), "valor",
                    valorGastoAnterior, novoValor, sessao.usuarioId());
        }
    }

    @Transactional
    public void reabrir(Sessao sessao, Long pagamentoId) {
        acesso.exigirPerfil(sessao, Perfil.ADMIN);

        Pagamento pagamento = pagamentos.findById(pagamentoId)
                .orElseThrow(() -> new NaoEncontradoException("pagamento não encontrado"));
        acesso.exigirObra(sessao, pagamento.getObra().getId());

        if (pagamento.getTipo() != TipoPagamento.DIARIA) {
            throw new RegraNegocioException("o pagamento não é de diárias");
        }
        if (pagamento.getStatus() != StatusPagamento.PENDENTE) {
            throw new RegraNegocioException("diárias já pagas não podem ser reabertas");
        }

        List<Diaria> fechadas = diarias.findByPagamentoId(pagamentoId);
        for (Diaria diaria : fechadas) {
            diaria.setStatus(StatusDiaria.ABERTA);
            diaria.setPagamento(null);
            auditoria.registrar("DIARIA", diaria.getId(), "status",
                    StatusDiaria.FECHADA, StatusDiaria.ABERTA, sessao.usuarioId());
        }
        diarias.saveAll(fechadas);
        diarias.flush();

        pagamentos.delete(pagamento);
        pagamentos.flush();
        auditoria.registrar("PAGAMENTO", pagamentoId, "status",
                StatusPagamento.PENDENTE, "REMOVIDO", sessao.usuarioId());
    }

    @Transactional
    public Diaria editar(Sessao sessao, Long diariaId, BigDecimal valor, BigDecimal adicional, String observacao) {
        return editar(sessao, diariaId, null, null, valor, adicional, observacao);
    }

    @Transactional
    public Diaria editar(Sessao sessao, Long diariaId, Long funcionarioId, LocalDate data,
                         BigDecimal valor, BigDecimal adicional, String observacao) {
        acesso.exigirPerfil(sessao, Perfil.ADMIN);

        Diaria diaria = diarias.findById(diariaId)
                .orElseThrow(() -> new NaoEncontradoException("diária não encontrada"));
        acesso.exigirObra(sessao, diaria.getObra().getId());

        if (diaria.getStatus() != StatusDiaria.ABERTA) {
            throw new RegraNegocioException("somente diária aberta pode ser editada");
        }

        Funcionario funcionarioFinal = diaria.getFuncionario();
        if (funcionarioId != null && !funcionarioId.equals(funcionarioFinal.getId())) {
            funcionarioFinal = funcionarios.findById(funcionarioId)
                    .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
            if (funcionarioFinal.getStatus() != StatusUsuario.ATIVO) {
                throw new RegraNegocioException("funcionário inativo não recebe diária");
            }
            acesso.exigirObra(sessao, funcionarioFinal.getObra().getId());
        }

        LocalDate dataFinal = data != null ? data : diaria.getData();
        if (data != null && data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("a data da diária não pode ser futura");
        }

        boolean mudouFuncionario = !funcionarioFinal.getId().equals(diaria.getFuncionario().getId());
        boolean mudouData = !dataFinal.equals(diaria.getData());
        if ((mudouFuncionario || mudouData)
                && diarias.existsByFuncionarioIdAndDataAndIdNot(funcionarioFinal.getId(), dataFinal, diariaId)) {
            throw new RegraNegocioException("já existe diária para este funcionário nesta data");
        }

        if (mudouFuncionario) {
            auditoria.registrar("DIARIA", diaria.getId(), "funcionario",
                    diaria.getFuncionario().getId(), funcionarioFinal.getId(), sessao.usuarioId());
            diaria.setFuncionario(funcionarioFinal);
            diaria.setObra(funcionarioFinal.getObra());
        }
        if (mudouData) {
            auditoria.registrar("DIARIA", diaria.getId(), "data",
                    diaria.getData(), dataFinal, sessao.usuarioId());
            diaria.setData(dataFinal);
        }
        if (valor != null) {
            if (valor.signum() <= 0) {
                throw new RegraNegocioException("valor da diária deve ser maior que zero");
            }
            auditoria.registrar("DIARIA", diaria.getId(), "valor", diaria.getValor(), valor, sessao.usuarioId());
            diaria.setValor(valor);
        }
        if (adicional != null) {
            if (adicional.signum() < 0) {
                throw new RegraNegocioException("adicional não pode ser negativo");
            }
            auditoria.registrar("DIARIA", diaria.getId(), "adicional", diaria.getAdicional(), adicional, sessao.usuarioId());
            diaria.setAdicional(adicional);
        }
        if (observacao != null) {
            String observacaoFinal = observacao.isBlank() ? null : observacao.trim();
            if (!java.util.Objects.equals(observacaoFinal, diaria.getObservacao())) {
                auditoria.registrar("DIARIA", diaria.getId(), "observacao",
                        diaria.getObservacao(), observacaoFinal, sessao.usuarioId());
                diaria.setObservacao(observacaoFinal);
            }
        }
        return diarias.save(diaria);
    }

    @Transactional(readOnly = true)
    public List<Diaria> abertas(Sessao sessao, Long funcionarioId) {
        Funcionario funcionario = funcionarios.findById(funcionarioId)
                .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
        acesso.exigirObra(sessao, funcionario.getObra().getId());
        return diarias.findByFuncionarioIdAndStatusOrderByDataAsc(funcionarioId, StatusDiaria.ABERTA);
    }

    @Transactional(readOnly = true)
    public List<Diaria> abertasPorObra(Sessao sessao, Long obraId) {
        Long alvo = obraId != null ? obraId : sessao.obraAtual();
        if (alvo == null) {
            return List.of();
        }
        acesso.exigirObra(sessao, alvo);
        return diarias.findByObraIdAndStatusOrderByFuncionarioIdAscDataAsc(alvo, StatusDiaria.ABERTA);
    }

    @Transactional(readOnly = true)
    public List<Diaria> historico(Sessao sessao, Long funcionarioId, LocalDate inicio, LocalDate fim) {
        return historico(sessao, funcionarioId, inicio, fim, null, null).itens();
    }

    @Transactional(readOnly = true)
    public Pagina<Diaria> historico(Sessao sessao, Long funcionarioId, LocalDate inicio, LocalDate fim,
                                    Integer pagina, Integer tamanho) {
        Funcionario funcionario = buscarFuncionario(sessao, funcionarioId);
        List<Diaria> todas = diarias.findByFuncionarioIdAndStatusInAndDataBetweenOrderByDataAsc(
                funcionarioId, STATUS_HISTORICO, inicio, fim);
        Pagina<Diaria> resultado = Paginacao.paginar(todas, pagina, tamanho);
        preencherPeriodo(resultado.itens());
        return resultado;
    }

    @Transactional(readOnly = true)
    public List<Diaria> historicoPorObra(Sessao sessao, Long obraId, LocalDate inicio, LocalDate fim) {
        return historicoPorObra(sessao, obraId, inicio, fim, null, null).itens();
    }

    @Transactional(readOnly = true)
    public Pagina<Diaria> historicoPorObra(Sessao sessao, Long obraId, LocalDate inicio, LocalDate fim,
                                           Integer pagina, Integer tamanho) {
        Long alvo = obraId != null ? obraId : sessao.obraAtual();
        if (alvo == null) {
            throw new RegraNegocioException("obra é obrigatória");
        }
        acesso.exigirObra(sessao, alvo);
        validarPeriodo(inicio, fim);
        List<Diaria> todas = diarias.findByObraIdAndStatusInAndDataBetweenOrderByFuncionarioIdAscDataAsc(
                alvo, STATUS_HISTORICO, inicio, fim);
        Pagina<Diaria> resultado = Paginacao.paginar(todas, pagina, tamanho);
        preencherPeriodo(resultado.itens());
        return resultado;
    }

    @Transactional(readOnly = true)
    public BigDecimal totalHistorico(Sessao sessao, Long funcionarioId, LocalDate inicio, LocalDate fim) {
        buscarFuncionario(sessao, funcionarioId);
        return totalOuZero(diarias.somarTotalPorFuncionario(
                funcionarioId, STATUS_HISTORICO, inicio, fim));
    }

    @Transactional(readOnly = true)
    public BigDecimal totalHistoricoPorObra(Sessao sessao, Long obraId, LocalDate inicio, LocalDate fim) {
        Long alvo = obraId != null ? obraId : sessao.obraAtual();
        if (alvo == null) {
            throw new RegraNegocioException("obra é obrigatória");
        }
        acesso.exigirObra(sessao, alvo);
        validarPeriodo(inicio, fim);
        return totalOuZero(diarias.somarTotalPorObra(alvo, STATUS_HISTORICO, inicio, fim));
    }

    private BigDecimal totalOuZero(BigDecimal total) {
        return total != null ? total : BigDecimal.ZERO;
    }

    /** Copia o período do fechamento para a resposta do histórico. */
    private void preencherPeriodo(List<Diaria> lista) {
        for (Diaria diaria : lista) {
            Pagamento pagamento = diaria.getPagamento();
            if (pagamento != null) {
                diaria.setPeriodoInicio(pagamento.getPeriodoInicio());
                diaria.setPeriodoFim(pagamento.getPeriodoFim());
            }
        }
    }

    @Transactional(readOnly = true)
    public Funcionario buscarFuncionario(Sessao sessao, Long funcionarioId) {
        Funcionario funcionario = funcionarios.findById(funcionarioId)
                .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
        acesso.exigirObra(sessao, funcionario.getObra().getId());
        return funcionario;
    }

    @Transactional(readOnly = true)
    public Obra buscarObra(Sessao sessao, Long obraId) {
        Long alvo = obraId != null ? obraId : sessao.obraAtual();
        if (alvo == null) {
            throw new RegraNegocioException("obra é obrigatória");
        }
        acesso.exigirObra(sessao, alvo);
        return obras.findById(alvo)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
    }
}
