package br.ueg.sgo.service;

import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.repository.UsuarioRepository;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.StatusObra;
import br.ueg.sgo.service.AcessoService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ObraService {

    private final ObraRepository obras;
    private final UsuarioRepository usuarios;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;

    public ObraService(ObraRepository obras, UsuarioRepository usuarios,
                       AcessoService acesso, AuditoriaService auditoria) {
        this.obras = obras;
        this.usuarios = usuarios;
        this.acesso = acesso;
        this.auditoria = auditoria;
    }

    @Transactional
    public Obra criarObra(Sessao sessao, String nome, String endereco) {
        acesso.exigirPermissao(sessao, Permissao.OBRAS);
        if (nome == null || nome.isBlank()) {
            throw new RegraNegocioException("nome da obra é obrigatório");
        }
        return obras.save(new Obra(nome.trim(), endereco));
    }

    @Transactional
    public Obra atualizarObra(Sessao sessao, Long id, String nome, String endereco) {
        acesso.exigirPermissao(sessao, Permissao.OBRAS);
        if (nome == null || nome.isBlank()) {
            throw new RegraNegocioException("nome da obra é obrigatório");
        }
        Obra obra = obras.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
        auditoria.registrar("OBRA", id, "nome", obra.getNome(), nome.trim(), sessao.usuarioId());
        obra.setNome(nome.trim());
        obra.setEndereco(endereco);
        return obras.save(obra);
    }

    @Transactional
    public void excluirObra(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.OBRAS);
        Obra obra = obras.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));

        usuarios.findByObras_Id(id).forEach(usuario -> usuario.getObras().remove(obra));
        auditoria.registrar("OBRA", id, "exclusao", obra.getNome(), null, sessao.usuarioId());
        try {
            obras.delete(obra);
            obras.flush();
        } catch (DataIntegrityViolationException e) {
            throw new RegraNegocioException(
                    "obra possui dados vinculados (funcionários, lançamentos ou movimentações) "
                            + "e não pode ser excluída");
        }
    }

    @Transactional
    public void inativarObra(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.OBRAS);
        Obra obra = obras.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
        auditoria.registrar("OBRA", id, "status", obra.getStatus(),
                StatusObra.INATIVA, sessao.usuarioId());
        obra.setStatus(StatusObra.INATIVA);
        obras.save(obra);
    }

    @Transactional
    public void reativarObra(Sessao sessao, Long id) {
        acesso.exigirPermissao(sessao, Permissao.OBRAS);
        Obra obra = obras.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
        auditoria.registrar("OBRA", id, "status", obra.getStatus(),
                StatusObra.ATIVA, sessao.usuarioId());
        obra.setStatus(StatusObra.ATIVA);
        obras.save(obra);
    }

    @Transactional(readOnly = true)
    public List<Obra> listarObras(Sessao sessao) {
        return listarObras(sessao, false, null);
    }

    @Transactional(readOnly = true)
    public List<Obra> listarObras(Sessao sessao, boolean todos) {
        return listarObras(sessao, todos, null);
    }

    @Transactional(readOnly = true)
    public List<Obra> listarObras(Sessao sessao, boolean todos, Long obraId) {
        return obras.findAll().stream()
                .filter(o -> todos || o.getStatus() == StatusObra.ATIVA)
                .filter(o -> sessao.temObra(o.getId()))
                .filter(o -> obraId == null || o.getId().equals(obraId))
                .toList();
    }
}
