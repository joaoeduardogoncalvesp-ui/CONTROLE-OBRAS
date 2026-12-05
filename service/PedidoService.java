package br.ueg.sgo.service;

import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.repository.FornecedorRepository;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.model.PedidoItem;
import br.ueg.sgo.model.PedidoOrcamento;
import br.ueg.sgo.model.DestinatarioTipo;
import br.ueg.sgo.model.StatusPedido;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.StatusOrdem;
import br.ueg.sgo.repository.OrdemRepository;
import br.ueg.sgo.repository.PedidoRepository;
import br.ueg.sgo.service.SequenciaService;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.service.AcessoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class PedidoService {

    private static final int DESCRICAO_MAX = 200;

    private final PedidoRepository pedidos;
    private final FornecedorRepository fornecedores;
    private final ObraRepository obras;
    private final OrdemRepository ordens;
    private final OrdemService ordemService;
    private final SequenciaService sequencia;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;

    public PedidoService(PedidoRepository pedidos,
                         FornecedorRepository fornecedores,
                         ObraRepository obras,
                         OrdemRepository ordens,
                         OrdemService ordemService,
                         SequenciaService sequencia,
                         AcessoService acesso,
                         AuditoriaService auditoria) {
        this.pedidos = pedidos;
        this.fornecedores = fornecedores;
        this.obras = obras;
        this.ordens = ordens;
        this.ordemService = ordemService;
        this.sequencia = sequencia;
        this.acesso = acesso;
        this.auditoria = auditoria;
    }

    public record ItemPedido(String descricao, BigDecimal quantidade, String unidade, String observacao) {
    }

    @Transactional
    public PedidoOrcamento criarPedido(Sessao sessao, Long obraId, DestinatarioTipo destinatarioTipo,
                                       Long fornecedorId, String destinatarioNome, String contato,
                                       List<ItemPedido> itens) {
        return criarPedido(sessao, obraId, destinatarioTipo, fornecedorId, destinatarioNome, contato,
                null, null, itens);
    }

    @Transactional
    public PedidoOrcamento criarPedido(Sessao sessao, Long obraId, DestinatarioTipo destinatarioTipo,
                                       Long fornecedorId, String destinatarioNome, String contato,
                                       String solicitanteNome, String solicitanteTelefone,
                                       List<ItemPedido> itens) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.ALMOXARIFADO, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);
        acesso.exigirObra(sessao, obraId);
        validarItens(itens);

        Obra obra = obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));

        PedidoOrcamento pedido = new PedidoOrcamento();
        pedido.setObra(obra);
        pedido.setDestinatarioTipo(destinatarioTipo == null ? DestinatarioTipo.AVULSO : destinatarioTipo);
        pedido.setStatus(StatusPedido.ENVIADO);
        pedido.setCriadoPor(sessao.usuarioId());
        aplicarDestinatario(pedido, fornecedorId, destinatarioNome, contato);
        aplicarSolicitante(pedido, solicitanteNome, solicitanteTelefone);
        substituirItens(pedido, itens);

        pedido.setNumero(sequencia.proximoNumero("PO"));
        PedidoOrcamento salvo = pedidos.save(pedido);
        auditoria.registrar("PEDIDO", salvo.getId(), "criado",
                null, salvo.getNumero(), sessao.usuarioId());
        return salvo;
    }

    @Transactional
    public PedidoOrcamento atualizarPedido(Sessao sessao, Long pedidoId, DestinatarioTipo destinatarioTipo,
                                           Long fornecedorId, String destinatarioNome, String contato,
                                           List<ItemPedido> itens) {
        return atualizarPedido(sessao, pedidoId, destinatarioTipo, fornecedorId, destinatarioNome, contato,
                null, null, itens);
    }

    @Transactional
    public PedidoOrcamento atualizarPedido(Sessao sessao, Long pedidoId, DestinatarioTipo destinatarioTipo,
                                           Long fornecedorId, String destinatarioNome, String contato,
                                           String solicitanteNome, String solicitanteTelefone,
                                           List<ItemPedido> itens) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.ALMOXARIFADO, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        PedidoOrcamento pedido = pedidos.findById(pedidoId)
                .orElseThrow(() -> new NaoEncontradoException("pedido não encontrado"));
        acesso.exigirObra(sessao, pedido.getObra().getId());

        if (pedido.getStatus() == StatusPedido.CANCELADO
                || pedido.getStatus() == StatusPedido.PEDIDO_FATURADO) {
            throw new RegraNegocioException("pedido "
                    + (pedido.getStatus() == StatusPedido.CANCELADO ? "cancelado" : "faturado")
                    + " não pode ser editado");
        }
        validarItens(itens);

        pedido.setDestinatarioTipo(destinatarioTipo == null ? DestinatarioTipo.AVULSO : destinatarioTipo);
        aplicarDestinatario(pedido, fornecedorId, destinatarioNome, contato);
        aplicarSolicitante(pedido, solicitanteNome, solicitanteTelefone);
        substituirItens(pedido, itens);

        PedidoOrcamento salvo = pedidos.save(pedido);
        if (salvo.getStatus() == StatusPedido.VIROU_ORDEM) {
            sincronizarOrdem(salvo, sessao);
        }

        auditoria.registrar("PEDIDO", pedidoId, "alterado", null, pedido.getNumero(), sessao.usuarioId());
        return salvo;
    }

    /**
     * Pedido que já gerou solicitação de pagamento: a solicitação continua
     * vinculada e passa a exibir os itens editados, que aparecem no PDF da ordem.
     */
    private void sincronizarOrdem(PedidoOrcamento pedido, Sessao sessao) {
        ordens.findByPedidoId(pedido.getId()).ifPresent(ordem -> {
            ordem.setDescricao(descricaoItens(pedido));
            ordens.save(ordem);
            auditoria.registrar("ORDEM", ordem.getId(), "alterado",
                    null, "itens do pedido " + pedido.getNumero(), sessao.usuarioId());
        });
    }

    private static String descricaoItens(PedidoOrcamento pedido) {
        String descricao = pedido.getItens().stream()
                .map(PedidoItem::getDescricao)
                .collect(java.util.stream.Collectors.joining("; "));
        return descricao.length() > DESCRICAO_MAX ? descricao.substring(0, DESCRICAO_MAX) : descricao;
    }

    @Transactional
    public void excluirPedido(Sessao sessao, Long pedidoId) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.ALMOXARIFADO, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        PedidoOrcamento pedido = pedidos.findById(pedidoId)
                .orElseThrow(() -> new NaoEncontradoException("pedido não encontrado"));
        acesso.exigirObra(sessao, pedido.getObra().getId());

        if (pedido.getStatus() == StatusPedido.PEDIDO_FATURADO) {
            throw new RegraNegocioException("pedido já faturado não pode ser excluído");
        }
        if (pedido.getStatus() == StatusPedido.VIROU_ORDEM) {
            cancelarOrdensDoPedido(pedido, sessao);
        }
        auditoria.registrar("PEDIDO", pedidoId, "exclusao", pedido.getNumero(), null, sessao.usuarioId());
        pedidos.delete(pedido);
        pedidos.flush();
    }

    /**
     * Antes de excluir um pedido que já gerou solicitação de pagamento, cancela
     * a solicitação pendente e desfaz o vínculo, liberando a exclusão.
     */
    private void cancelarOrdensDoPedido(PedidoOrcamento pedido, Sessao sessao) {
        ordens.findByPedidoId(pedido.getId()).ifPresent(ordem -> {
            if (ordem.getStatus() == StatusOrdem.PAGA) {
                throw new RegraNegocioException("pedido com solicitação paga não pode ser excluído");
            }
            if (ordem.getStatus() != StatusOrdem.CANCELADA) {
                ordemService.cancelar(sessao, ordem.getId());
            }
            ordem.setPedido(null);
            ordens.save(ordem);
        });
        ordens.flush();
        StatusPedido anterior = pedido.getStatus();
        pedido.setStatus(StatusPedido.ENVIADO);
        pedidos.save(pedido);
        auditoria.registrar("PEDIDO", pedido.getId(), "status",
                anterior, StatusPedido.ENVIADO, sessao.usuarioId());
    }

    private void validarItens(List<ItemPedido> itens) {
        if (itens == null || itens.isEmpty()) {
            throw new RegraNegocioException("adicione ao menos um item");
        }
        for (ItemPedido item : itens) {
            if (item.quantidade() == null || item.quantidade().signum() <= 0) {
                throw new RegraNegocioException("quantidade deve ser maior que zero");
            }
            if (item.descricao() == null || item.descricao().isBlank()) {
                throw new RegraNegocioException("descrição do item é obrigatória");
            }
        }
    }

    private void aplicarDestinatario(PedidoOrcamento pedido, Long fornecedorId,
                                     String destinatarioNome, String contato) {
        if (pedido.getDestinatarioTipo() == DestinatarioTipo.FORNECEDOR) {
            Fornecedor fornecedor = fornecedores.findById(fornecedorId)
                    .orElseThrow(() -> new NaoEncontradoException("fornecedor não encontrado"));
            if (!fornecedor.isAtivo()) {
                throw new RegraNegocioException("fornecedor inativo não aparece em novas seleções");
            }
            if (!fornecedor.temContato()) {
                throw new RegraNegocioException("fornecedor sem contato preenchido");
            }
            pedido.setFornecedor(fornecedor);
            pedido.setDestinatarioNome(fornecedor.getNome());
            pedido.setContato(fornecedor.getTelefone() != null ? fornecedor.getTelefone() : fornecedor.getEmail());
        } else {
            pedido.setFornecedor(null);
            pedido.setDestinatarioNome(normalizar(destinatarioNome));
            pedido.setContato(normalizar(contato));
        }
    }

    private void aplicarSolicitante(PedidoOrcamento pedido, String solicitanteNome,
                                    String solicitanteTelefone) {
        pedido.setSolicitanteNome(normalizar(solicitanteNome));
        pedido.setSolicitanteTelefone(normalizar(solicitanteTelefone));
    }

    private String normalizar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private void substituirItens(PedidoOrcamento pedido, List<ItemPedido> itens) {
        pedido.getItens().clear();
        for (ItemPedido item : itens) {
            pedido.adicionarItem(new PedidoItem(item.descricao().trim(), item.quantidade(),
                    item.unidade() == null || item.unidade().isBlank() ? "UN" : item.unidade(), item.observacao()));
        }
    }

    @Transactional
    public void cancelarPedido(Sessao sessao, Long pedidoId) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.ALMOXARIFADO, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        PedidoOrcamento pedido = pedidos.findById(pedidoId)
                .orElseThrow(() -> new NaoEncontradoException("pedido não encontrado"));
        acesso.exigirObra(sessao, pedido.getObra().getId());

        if (pedido.getStatus() != StatusPedido.ENVIADO) {
            throw new RegraNegocioException("somente pedido ENVIADO pode ser cancelado");
        }
        pedido.setStatus(StatusPedido.CANCELADO);
        pedidos.save(pedido);
        auditoria.registrar("PEDIDO", pedidoId, "status", StatusPedido.ENVIADO, StatusPedido.CANCELADO, sessao.usuarioId());
    }

    /**
     * Reativa um pedido cancelado, devolvendo-o para ENVIADO para que volte a
     * ficar disponível para edição, nova solicitação de pagamento e cancelamento.
     */
    @Transactional
    public PedidoOrcamento reativarPedido(Sessao sessao, Long pedidoId) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.ALMOXARIFADO, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        PedidoOrcamento pedido = pedidos.findById(pedidoId)
                .orElseThrow(() -> new NaoEncontradoException("pedido não encontrado"));
        acesso.exigirObra(sessao, pedido.getObra().getId());
        StatusPedido anterior = pedido.getStatus();

        if (anterior == StatusPedido.ENVIADO || anterior == StatusPedido.VIROU_ORDEM) {
            // Já está disponível; a reativação é idempotente.
            pedido.setStatus(StatusPedido.ENVIADO);
            PedidoOrcamento salvo = pedidos.save(pedido);
            if (anterior != StatusPedido.ENVIADO) {
                auditoria.registrar("PEDIDO", pedidoId, "status",
                        anterior, StatusPedido.ENVIADO, sessao.usuarioId());
            }
            return salvo;
        }
        if (anterior != StatusPedido.CANCELADO) {
            throw new RegraNegocioException("somente pedido cancelado pode ser reativado");
        }
        pedido.setStatus(StatusPedido.ENVIADO);
        PedidoOrcamento salvo = pedidos.save(pedido);
        auditoria.registrar("PEDIDO", pedidoId, "status",
                StatusPedido.CANCELADO, StatusPedido.ENVIADO, sessao.usuarioId());
        return salvo;
    }

    @Transactional(readOnly = true)
    public PedidoOrcamento buscarPedido(Sessao sessao, Long pedidoId) {
        PedidoOrcamento pedido = pedidos.findById(pedidoId)
                .orElseThrow(() -> new NaoEncontradoException("pedido não encontrado"));
        acesso.exigirObra(sessao, pedido.getObra().getId());
        return pedido;
    }

    @Transactional(readOnly = true)
    public List<PedidoOrcamento> listarPedidos(Sessao sessao, Long obraId) {
        if (obraId != null) {
            acesso.exigirObra(sessao, obraId);
        }
        return pedidos.findAll().stream()
                .filter(p -> (obraId == null || p.getObra().getId().equals(obraId)))
                .filter(p -> sessao.temObra(p.getObra().getId()))
                .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                .toList();
    }

    /**
     * Monta o texto do pedido para copiar e enviar ao destinatário (RF34).
     */
    public String textoPedido(PedidoOrcamento pedido) {
        StringBuilder texto = new StringBuilder();
        texto.append("Olá! Segue pedido de orçamento ").append(pedido.getNumero())
                .append(" da obra ").append(pedido.getObra().getNome()).append(".\n");
        for (PedidoItem item : pedido.getItens()) {
            texto.append("- ").append(item.getQuantidade().stripTrailingZeros().toPlainString())
                    .append(" ").append(item.getUnidade()).append(" ")
                    .append(item.getDescricao()).append("\n");
        }
        texto.append("Obrigado!");
        return texto.toString();
    }
}
