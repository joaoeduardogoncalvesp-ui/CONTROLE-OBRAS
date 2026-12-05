package br.ueg.sgo.service;

import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.service.AcessoService;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Ferramenta;
import br.ueg.sgo.model.FerramentaObra;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.repository.FerramentaObraRepository;
import br.ueg.sgo.repository.FerramentaRepository;
import br.ueg.sgo.repository.ObraRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class FerramentaService {

    private final FerramentaRepository ferramentas;
    private final FerramentaObraRepository porObra;
    private final ObraRepository obras;
    private final AcessoService acesso;

    public FerramentaService(FerramentaRepository ferramentas,
                             FerramentaObraRepository porObra,
                             ObraRepository obras,
                             AcessoService acesso) {
        this.ferramentas = ferramentas;
        this.porObra = porObra;
        this.obras = obras;
        this.acesso = acesso;
    }

    public record FerramentaView(Long id, String nome, String unidade, String observacao,
                                 int quantidadeNaObra, String criadoEm) {
    }

    @Transactional
    public Ferramenta cadastrar(Sessao sessao, String nome, String unidade, String observacao) {
        acesso.exigirAcao(sessao, Permissao.FERRAMENTAS, Perfil.ALMOXARIFADO, Perfil.ADMIN);

        if (nome == null || nome.isBlank()) {
            throw new RegraNegocioException("nome da ferramenta é obrigatório");
        }
        ferramentas.findByNomeIgnoreCase(nome.trim()).ifPresent(f -> {
            throw new RegraNegocioException("já existe ferramenta com esse nome");
        });
        String unidadeFinal = unidade == null || unidade.isBlank() ? "UN" : unidade.trim();
        return ferramentas.save(new Ferramenta(nome.trim(), unidadeFinal, observacao));
    }

    @Transactional
    public Ferramenta atualizar(Sessao sessao, Long ferramentaId, String nome,
                                String unidade, String observacao) {
        acesso.exigirAcao(sessao, Permissao.FERRAMENTAS, Perfil.ALMOXARIFADO, Perfil.ADMIN);

        if (nome == null || nome.isBlank()) {
            throw new RegraNegocioException("nome da ferramenta é obrigatório");
        }
        Ferramenta ferramenta = ferramentas.findById(ferramentaId)
                .orElseThrow(() -> new NaoEncontradoException("ferramenta não encontrada"));
        ferramentas.findByNomeIgnoreCase(nome.trim()).ifPresent(outra -> {
            if (!outra.getId().equals(ferramentaId)) {
                throw new RegraNegocioException("já existe ferramenta com esse nome");
            }
        });
        ferramenta.setNome(nome.trim());
        ferramenta.setUnidade(unidade == null || unidade.isBlank() ? "UN" : unidade.trim());
        ferramenta.setObservacao(observacao);
        return ferramentas.save(ferramenta);
    }

    @Transactional
    public void excluir(Sessao sessao, Long ferramentaId) {
        acesso.exigirAcao(sessao, Permissao.FERRAMENTAS, Perfil.ALMOXARIFADO, Perfil.ADMIN);

        Ferramenta ferramenta = ferramentas.findById(ferramentaId)
                .orElseThrow(() -> new NaoEncontradoException("ferramenta não encontrada"));
        porObra.deleteAll(porObra.findByFerramentaId(ferramentaId));
        ferramentas.delete(ferramenta);
    }

    @Transactional
    public FerramentaObra ajustar(Sessao sessao, Long ferramentaId, Long obraId, int quantidade) {
        acesso.exigirAcao(sessao, Permissao.FERRAMENTAS, Perfil.ALMOXARIFADO, Perfil.ADMIN);
        acesso.exigirObra(sessao, obraId);

        if (quantidade < 0) {
            throw new RegraNegocioException("quantidade não pode ser negativa");
        }
        Ferramenta ferramenta = ferramentas.findById(ferramentaId)
                .orElseThrow(() -> new NaoEncontradoException("ferramenta não encontrada"));
        Obra obra = obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));

        FerramentaObra registro = porObra.findByFerramentaIdAndObraId(ferramentaId, obraId)
                .orElseGet(() -> {
                    FerramentaObra novo = new FerramentaObra();
                    novo.setFerramenta(ferramenta);
                    novo.setObra(obra);
                    return novo;
                });
        registro.setQuantidade(quantidade);
        return porObra.save(registro);
    }

    @Transactional(readOnly = true)
    public Obra buscarObra(Sessao sessao, Long obraId) {
        acesso.exigirObra(sessao, obraId);
        return obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
    }

    @Transactional(readOnly = true)
    public List<FerramentaView> listar(Sessao sessao, Long obraId) {
        acesso.exigirObra(sessao, obraId);

        List<Ferramenta> todas = ferramentas.findAll();
        List<FerramentaView> views = new ArrayList<>();

        for (Ferramenta ferramenta : todas) {
            List<FerramentaObra> registros = porObra.findAll().stream()
                    .filter(r -> r.getFerramenta().getId().equals(ferramenta.getId()))
                    .toList();

            int naObra = registros.stream()
                    .filter(r -> r.getObra().getId().equals(obraId))
                    .mapToInt(FerramentaObra::getQuantidade)
                    .findFirst()
                    .orElse(0);

            String criadoEm = registros.stream()
                    .filter(r -> r.getObra().getId().equals(obraId))
                    .map(FerramentaObra::getCriadoEm)
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .orElse(ferramenta.getCriadoEm())
                    .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

            views.add(new FerramentaView(ferramenta.getId(), ferramenta.getNome(),
                    ferramenta.getUnidade(), ferramenta.getObservacao(), naObra, criadoEm));
        }
        return views;
    }
}
