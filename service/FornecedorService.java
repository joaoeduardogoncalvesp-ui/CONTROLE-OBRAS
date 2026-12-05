package br.ueg.sgo.service;

import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.repository.FornecedorRepository;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.model.TipoDocumento;
import br.ueg.sgo.service.DocumentoValidator;
import br.ueg.sgo.service.PixValidator;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.service.AcessoService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
public class FornecedorService {

    private final FornecedorRepository fornecedores;
    private final ObraRepository obras;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;

    public FornecedorService(FornecedorRepository fornecedores,
                             ObraRepository obras,
                             AcessoService acesso,
                             AuditoriaService auditoria) {
        this.fornecedores = fornecedores;
        this.obras = obras;
        this.acesso = acesso;
        this.auditoria = auditoria;
    }

    @Transactional
    public Fornecedor criarFornecedor(Sessao sessao, String nome, TipoDocumento tipoDocumento,
                                      String documento, String telefone, String email,
                                      String tipoChavePix, String chavePix) {
        return criarFornecedor(sessao, nome, tipoDocumento, documento, telefone, email,
                tipoChavePix, chavePix, null, null);
    }

    @Transactional
    public Fornecedor criarFornecedor(Sessao sessao, String nome, TipoDocumento tipoDocumento,
                                      String documento, String telefone, String email,
                                      String tipoChavePix, String chavePix, String contato) {
        return criarFornecedor(sessao, nome, tipoDocumento, documento, telefone, email,
                tipoChavePix, chavePix, contato, null);
    }

    @Transactional
    public Fornecedor criarFornecedor(Sessao sessao, String nome, TipoDocumento tipoDocumento,
                                      String documento, String telefone, String email,
                                      String tipoChavePix, String chavePix, String contato,
                                      Set<Long> obrasPermitidas) {
        acesso.exigirPermissao(sessao, Permissao.FORNECEDORES);

        if (nome == null || nome.isBlank()) {
            throw new RegraNegocioException("nome do fornecedor é obrigatório");
        }
        String numero = documento == null ? "" : documento.replaceAll("\\D", "");
        boolean valido = tipoDocumento == TipoDocumento.CPF
                ? DocumentoValidator.cpfValido(numero)
                : DocumentoValidator.cnpjValido(numero);
        if (!valido) {
            throw new RegraNegocioException("documento inválido");
        }
        fornecedores.findByDocumento(numero).ifPresent(f -> {
            throw new RegraNegocioException("documento já cadastrado");
        });

        String tipoPix = normalizarTipoPix(tipoChavePix);
        validarPix(tipoPix, chavePix);

        Fornecedor fornecedor = new Fornecedor();
        fornecedor.setNome(nome.trim());
        fornecedor.setTipoDocumento(tipoDocumento);
        fornecedor.setDocumento(numero);
        fornecedor.setContato(contato == null || contato.isBlank() ? null : contato.trim());
        fornecedor.setTelefone(telefone == null ? null : telefone.trim());
        fornecedor.setEmail(email == null ? null : email.trim());
        fornecedor.setTipoChavePix(tipoPix);
        fornecedor.setChavePix(chavePix == null || chavePix.isBlank() ? null : chavePix.trim());
        fornecedor.setStatus(StatusUsuario.ATIVO);
        aplicarObras(sessao, fornecedor, obrasPermitidas);
        return fornecedores.save(fornecedor);
    }

    @Transactional
    public Fornecedor atualizarFornecedor(Sessao sessao, Long id, String nome, TipoDocumento tipoDocumento,
                                          String documento, String telefone, String email,
                                          String tipoChavePix, String chavePix) {
        return atualizarFornecedor(sessao, id, nome, tipoDocumento, documento, telefone, email,
                tipoChavePix, chavePix, null, null);
    }

    @Transactional
    public Fornecedor atualizarFornecedor(Sessao sessao, Long id, String nome, TipoDocumento tipoDocumento,
                                          String documento, String telefone, String email,
                                          String tipoChavePix, String chavePix, String contato) {
        return atualizarFornecedor(sessao, id, nome, tipoDocumento, documento, telefone, email,
                tipoChavePix, chavePix, contato, null);
    }

    @Transactional
    public Fornecedor atualizarFornecedor(Sessao sessao, Long id, String nome, TipoDocumento tipoDocumento,
                                          String documento, String telefone, String email,
                                          String tipoChavePix, String chavePix, String contato,
                                          Set<Long> obrasPermitidas) {
        acesso.exigirPermissao(sessao, Permissao.FORNECEDORES);
        Fornecedor fornecedor = fornecedores.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("fornecedor não encontrado"));

        if (nome == null || nome.isBlank()) {
            throw new RegraNegocioException("nome do fornecedor é obrigatório");
        }
        String numero = documento == null ? "" : documento.replaceAll("\\D", "");
        boolean valido = tipoDocumento == TipoDocumento.CPF
                ? DocumentoValidator.cpfValido(numero)
                : DocumentoValidator.cnpjValido(numero);
        if (!valido) {
            throw new RegraNegocioException("documento inválido");
        }
        fornecedores.findByDocumento(numero).ifPresent(outro -> {
            if (!outro.getId().equals(id)) {
                throw new RegraNegocioException("documento já cadastrado");
            }
        });

        String tipoPix = normalizarTipoPix(tipoChavePix);
        validarPix(tipoPix, chavePix);

        auditoria.registrar("FORNECEDOR", id, "nome", fornecedor.getNome(), nome.trim(), sessao.usuarioId());
        fornecedor.setNome(nome.trim());
        fornecedor.setTipoDocumento(tipoDocumento);
        fornecedor.setDocumento(numero);
        fornecedor.setContato(contato == null || contato.isBlank() ? null : contato.trim());
        fornecedor.setTelefone(telefone == null ? null : telefone.trim());
        fornecedor.setEmail(email == null ? null : email.trim());
        fornecedor.setTipoChavePix(tipoPix);
        fornecedor.setChavePix(chavePix == null || chavePix.isBlank() ? null : chavePix.trim());
        aplicarObras(sessao, fornecedor, obrasPermitidas);
        return fornecedores.save(fornecedor);
    }

    @Transactional
    public void inativarFornecedor(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.FORNECEDORES);
        Fornecedor fornecedor = fornecedores.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("fornecedor não encontrado"));
        auditoria.registrar("FORNECEDOR", id, "status", fornecedor.getStatus(),
                StatusUsuario.INATIVO, sessao.usuarioId());
        fornecedor.setStatus(StatusUsuario.INATIVO);
        fornecedores.save(fornecedor);
    }

    @Transactional
    public void reativarFornecedor(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.FORNECEDORES);
        Fornecedor fornecedor = fornecedores.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("fornecedor não encontrado"));
        auditoria.registrar("FORNECEDOR", id, "status", fornecedor.getStatus(),
                StatusUsuario.ATIVO, sessao.usuarioId());
        fornecedor.setStatus(StatusUsuario.ATIVO);
        fornecedores.save(fornecedor);
    }

    @Transactional
    public void excluirFornecedor(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.FORNECEDORES);
        Fornecedor fornecedor = fornecedores.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("fornecedor não encontrado"));
        auditoria.registrar("FORNECEDOR", id, "exclusao",
                fornecedor.getNome(), null, sessao.usuarioId());
        try {
            fornecedores.delete(fornecedor);
            fornecedores.flush();
        } catch (DataIntegrityViolationException e) {
            throw new RegraNegocioException(
                    "fornecedor possui pedidos ou ordens vinculados e não pode ser excluído");
        }
    }

    @Transactional(readOnly = true)
    public List<Fornecedor> listarFornecedores(Sessao sessao) {
        return fornecedores.findByStatusOrderByIdAsc(StatusUsuario.ATIVO);
    }

    @Transactional(readOnly = true)
    public List<Fornecedor> listarFornecedores(Sessao sessao, boolean todos) {
        return listarFornecedores(sessao, todos, null);
    }

    @Transactional(readOnly = true)
    public List<Fornecedor> listarFornecedores(Sessao sessao, boolean todos, Long obraId) {
        List<Fornecedor> lista = todos ? fornecedores.findAllByOrderByIdAsc()
                : fornecedores.findByStatusOrderByIdAsc(StatusUsuario.ATIVO);
        if (obraId == null) {
            return lista;
        }
        acesso.exigirObra(sessao, obraId);
        return lista.stream()
                .filter(f -> f.getObras().stream()
                        .anyMatch(obra -> obra.getId().equals(obraId)))
                .toList();
    }

    private void aplicarObras(Sessao sessao, Fornecedor fornecedor, Set<Long> obrasPermitidas) {
        if (obrasPermitidas == null) {
            return;
        }
        if (obrasPermitidas.isEmpty()) {
            throw new RegraNegocioException("selecione ao menos uma obra para o fornecedor");
        }
        fornecedor.getObras().clear();
        for (Long obraId : obrasPermitidas) {
            if (obraId == null) {
                continue;
            }
            acesso.exigirObra(sessao, obraId);
            Obra obra = obras.findById(obraId)
                    .orElseThrow(() -> new NaoEncontradoException("obra não encontrada: " + obraId));
            fornecedor.getObras().add(obra);
        }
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
