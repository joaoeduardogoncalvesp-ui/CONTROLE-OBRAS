package br.ueg.sgo.service;

import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.repository.FuncionarioRepository;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.service.DocumentoValidator;
import br.ueg.sgo.service.PixValidator;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.service.AcessoService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class FuncionarioService {

    private final FuncionarioRepository funcionarios;
    private final ObraRepository obras;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;

    public FuncionarioService(FuncionarioRepository funcionarios,
                              ObraRepository obras,
                              AcessoService acesso,
                              AuditoriaService auditoria) {
        this.funcionarios = funcionarios;
        this.obras = obras;
        this.acesso = acesso;
        this.auditoria = auditoria;
    }

    @Transactional
    public Funcionario criarFuncionario(Sessao sessao, Long obraId, String nome, String cpf,
                                        String funcao, BigDecimal valorDiaria, String chavePix) {
        return criarFuncionario(sessao, obraId, nome, cpf, funcao, null, valorDiaria, null, chavePix);
    }

    @Transactional
    public Funcionario criarFuncionario(Sessao sessao, Long obraId, String nome, String cpf,
                                        String funcao, BigDecimal valorDiaria,
                                        String tipoChavePix, String chavePix) {
        return criarFuncionario(sessao, obraId, nome, cpf, funcao, null, valorDiaria,
                tipoChavePix, chavePix);
    }

    @Transactional
    public Funcionario criarFuncionario(Sessao sessao, Long obraId, String nome, String cpf,
                                        String funcao, String telefone, BigDecimal valorDiaria,
                                        String tipoChavePix, String chavePix) {
        acesso.exigirPermissao(sessao, Permissao.FUNCIONARIOS);
        acesso.exigirObra(sessao, obraId);

        if (nome == null || nome.isBlank() || cpf == null || cpf.isBlank()) {
            throw new RegraNegocioException("nome e CPF são obrigatórios");
        }
        if (!DocumentoValidator.cpfValido(cpf)) {
            throw new RegraNegocioException("CPF inválido");
        }
        String numero = cpf.replaceAll("\\D", "");
        funcionarios.findByCpf(numero).ifPresent(f -> {
            throw new RegraNegocioException("CPF já cadastrado");
        });

        String tipoPix = normalizarTipoPix(tipoChavePix);
        validarPix(tipoPix, chavePix);

        Obra obra = obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));

        Funcionario funcionario = new Funcionario();
        funcionario.setObra(obra);
        funcionario.setNome(nome.trim());
        funcionario.setCpf(numero);
        funcionario.setFuncao(funcao);
        funcionario.setTelefone(normalizarTelefone(telefone));
        funcionario.setValorDiaria(valorDiaria);
        funcionario.setTipoChavePix(tipoPix);
        funcionario.setChavePix(chavePix == null || chavePix.isBlank() ? null : chavePix.trim());
        funcionario.setStatus(StatusUsuario.ATIVO);
        return funcionarios.save(funcionario);
    }

    @Transactional
    public Funcionario atualizarFuncionario(Sessao sessao, Long id, String nome, String cpf,
                                            String funcao, BigDecimal valorDiaria,
                                            String tipoChavePix, String chavePix) {
        return atualizarFuncionario(sessao, id, nome, cpf, funcao, null, valorDiaria,
                tipoChavePix, chavePix);
    }

    @Transactional
    public Funcionario atualizarFuncionario(Sessao sessao, Long id, String nome, String cpf,
                                            String funcao, String telefone, BigDecimal valorDiaria,
                                            String tipoChavePix, String chavePix) {
        acesso.exigirPermissao(sessao, Permissao.FUNCIONARIOS);
        Funcionario funcionario = funcionarios.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
        acesso.exigirObra(sessao, funcionario.getObra().getId());

        if (nome == null || nome.isBlank() || cpf == null || cpf.isBlank()) {
            throw new RegraNegocioException("nome e CPF são obrigatórios");
        }
        if (!DocumentoValidator.cpfValido(cpf)) {
            throw new RegraNegocioException("CPF inválido");
        }
        String numero = cpf.replaceAll("\\D", "");
        funcionarios.findByCpf(numero).ifPresent(outro -> {
            if (!outro.getId().equals(id)) {
                throw new RegraNegocioException("CPF já cadastrado");
            }
        });

        String tipoPix = normalizarTipoPix(tipoChavePix);
        validarPix(tipoPix, chavePix);

        auditoria.registrar("FUNCIONARIO", id, "nome", funcionario.getNome(), nome.trim(), sessao.usuarioId());
        funcionario.setNome(nome.trim());
        funcionario.setCpf(numero);
        funcionario.setFuncao(funcao);
        funcionario.setTelefone(normalizarTelefone(telefone));
        funcionario.setValorDiaria(valorDiaria);
        funcionario.setTipoChavePix(tipoPix);
        funcionario.setChavePix(chavePix == null || chavePix.isBlank() ? null : chavePix.trim());
        return funcionarios.save(funcionario);
    }

    @Transactional
    public void inativarFuncionario(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.FUNCIONARIOS);
        Funcionario funcionario = funcionarios.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
        auditoria.registrar("FUNCIONARIO", id, "status", funcionario.getStatus(),
                StatusUsuario.INATIVO, sessao.usuarioId());
        funcionario.setStatus(StatusUsuario.INATIVO);
        funcionarios.save(funcionario);
    }

    @Transactional
    public void reativarFuncionario(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.FUNCIONARIOS);
        Funcionario funcionario = funcionarios.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
        auditoria.registrar("FUNCIONARIO", id, "status", funcionario.getStatus(),
                StatusUsuario.ATIVO, sessao.usuarioId());
        funcionario.setStatus(StatusUsuario.ATIVO);
        funcionarios.save(funcionario);
    }

    @Transactional
    public void excluirFuncionario(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.FUNCIONARIOS);
        Funcionario funcionario = funcionarios.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("funcionário não encontrado"));
        acesso.exigirObra(sessao, funcionario.getObra().getId());
        auditoria.registrar("FUNCIONARIO", id, "exclusao",
                funcionario.getNome(), null, sessao.usuarioId());
        try {
            funcionarios.delete(funcionario);
            funcionarios.flush();
        } catch (DataIntegrityViolationException e) {
            throw new RegraNegocioException(
                    "funcionário possui diárias vinculadas e não pode ser excluído");
        }
    }

    @Transactional(readOnly = true)
    public List<Funcionario> listarTodosFuncionarios(Sessao sessao, boolean somenteAtivos) {
        acesso.exigirPermissao(sessao, Permissao.FUNCIONARIOS);
        return funcionarios.findAll().stream()
                .filter(f -> sessao.temObra(f.getObra().getId()))
                .filter(f -> !somenteAtivos || f.getStatus() == StatusUsuario.ATIVO)
                .sorted(java.util.Comparator.comparing(
                        (Funcionario f) -> f.getObra().getNome())
                        .thenComparing(Funcionario::getNome))
                .toList();
    }

    @Transactional(readOnly = true)
    public Obra buscarObra(Sessao sessao, Long obraId) {
        acesso.exigirObra(sessao, obraId);
        return obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
    }

    @Transactional(readOnly = true)
    public List<Funcionario> listarFuncionarios(Sessao sessao, Long obraId, boolean somenteAtivos) {
        acesso.exigirObra(sessao, obraId);
        return somenteAtivos
                ? funcionarios.findByObraIdAndStatusOrderByIdAsc(obraId, StatusUsuario.ATIVO)
                : funcionarios.findByObraIdOrderByIdAsc(obraId);
    }

    private String normalizarTelefone(String telefone) {
        if (telefone == null || telefone.isBlank()) {
            return null;
        }
        return telefone.trim();
    }

    private String normalizarTipoPix(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return null;
        }
        return PixValidator.normalizarTipo(tipo);
    }

    private void validarPix(String tipo, String chave) {
        if (chave != null && !chave.isBlank()) {
            PixValidator.validar(tipo, chave);
        }
    }
}
