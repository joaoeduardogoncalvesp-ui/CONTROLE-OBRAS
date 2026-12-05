package br.ueg.sgo.service;

import br.ueg.sgo.service.AcessoService;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.repository.GastoRepository;
import br.ueg.sgo.repository.ObraRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class GastoService {

    private final GastoRepository gastos;
    private final ObraRepository obras;
    private final AcessoService acesso;

    public GastoService(GastoRepository gastos, ObraRepository obras, AcessoService acesso) {
        this.gastos = gastos;
        this.obras = obras;
        this.acesso = acesso;
    }

    public record ListaGastos(List<Gasto> itens, BigDecimal total) {
    }

    @Transactional(readOnly = true)
    public Obra buscarObra(Sessao sessao, Long obraId) {
        acesso.exigirAcao(sessao, Permissao.GASTOS, Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.GESTOR);
        acesso.exigirObra(sessao, obraId);
        return obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
    }

    @Transactional(readOnly = true)
    public ListaGastos listar(Sessao sessao, Long obraId, CategoriaGasto categoria,
                              LocalDate inicio, LocalDate fim) {
        acesso.exigirAcao(sessao, Permissao.GASTOS, Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.GESTOR);
        if (obraId != null) {
            acesso.exigirObra(sessao, obraId);
        }

        List<Gasto> itens = gastos.buscar(obraId, categoria, inicio, fim).stream()
                .filter(g -> sessao.temObra(g.getObra().getId()))
                .toList();
        BigDecimal total = itens.stream()
                .map(Gasto::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ListaGastos(itens, total);
    }
}
