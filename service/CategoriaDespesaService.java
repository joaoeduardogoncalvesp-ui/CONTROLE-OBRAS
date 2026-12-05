package br.ueg.sgo.service;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.CategoriaDespesaCadastro;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.repository.CategoriaDespesaRepository;
import br.ueg.sgo.repository.LancamentoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoriaDespesaService {

    private final CategoriaDespesaRepository categorias;
    private final LancamentoRepository lancamentos;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;

    public CategoriaDespesaService(CategoriaDespesaRepository categorias,
                                   LancamentoRepository lancamentos,
                                   AcessoService acesso,
                                   AuditoriaService auditoria) {
        this.categorias = categorias;
        this.lancamentos = lancamentos;
        this.acesso = acesso;
        this.auditoria = auditoria;
    }

    @Transactional(readOnly = true)
    public List<CategoriaDespesaCadastro> listar(Sessao sessao) {
        return categorias.findAllByOrderByNomeAsc();
    }

    @Transactional
    public CategoriaDespesaCadastro criar(Sessao sessao, String nome) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        String limpo = validarNome(nome);
        if (categorias.findByNomeIgnoreCase(limpo).isPresent()) {
            throw new RegraNegocioException("categoria já cadastrada");
        }

        CategoriaDespesaCadastro salva = categorias.save(new CategoriaDespesaCadastro(limpo));
        auditoria.registrar("CATEGORIA_DESPESA", salva.getId(), "criado",
                null, salva.getNome(), sessao.usuarioId());
        return salva;
    }

    @Transactional
    public CategoriaDespesaCadastro atualizar(Sessao sessao, Long categoriaId, String nome) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        CategoriaDespesaCadastro categoria = categorias.findById(categoriaId)
                .orElseThrow(() -> new NaoEncontradoException("categoria não encontrada"));
        String limpo = validarNome(nome);
        categorias.findByNomeIgnoreCase(limpo).ifPresent(outra -> {
            if (!outra.getId().equals(categoriaId)) {
                throw new RegraNegocioException("categoria já cadastrada");
            }
        });

        String anterior = categoria.getNome();
        if (!anterior.equals(limpo)) {
            lancamentos.renomearCategoria(anterior, limpo);
            categoria.setNome(limpo);
            auditoria.registrar("CATEGORIA_DESPESA", categoriaId, "nome",
                    anterior, limpo, sessao.usuarioId());
        }
        return categorias.save(categoria);
    }

    @Transactional
    public void excluir(Sessao sessao, Long categoriaId) {
        acesso.exigirAcao(sessao, Permissao.PRESTACOES, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        CategoriaDespesaCadastro categoria = categorias.findById(categoriaId)
                .orElseThrow(() -> new NaoEncontradoException("categoria não encontrada"));
        if (lancamentos.existsByCategoriaNomeIgnoreCase(categoria.getNome())) {
            throw new RegraNegocioException("categoria em uso por lançamentos de prestação");
        }
        categorias.delete(categoria);
        auditoria.registrar("CATEGORIA_DESPESA", categoriaId, "exclusao",
                categoria.getNome(), null, sessao.usuarioId());
    }

    private String validarNome(String nome) {
        if (nome == null || nome.isBlank()) {
            throw new RegraNegocioException("nome da categoria é obrigatório");
        }
        String limpo = nome.trim();
        if (limpo.length() > 80) {
            throw new RegraNegocioException("nome da categoria deve ter no máximo 80 caracteres");
        }
        return limpo;
    }
}
