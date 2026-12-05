package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.PedidoOrcamento;
import br.ueg.sgo.model.Prestacao;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.CategoriaDespesa;
import br.ueg.sgo.model.DestinatarioTipo;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.TipoDocumento;
import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.service.AcessoService;
import br.ueg.sgo.service.AutenticacaoService;
import br.ueg.sgo.service.PedidoService;
import br.ueg.sgo.service.DiariaService;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.service.Pagina;
import br.ueg.sgo.service.Paginacao;
import br.ueg.sgo.service.PixValidator;
import br.ueg.sgo.service.PrestacaoService;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.service.RelatorioService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Testes de conformidade e de cobertura dos fluxos de serviço que a interface
 * passou a usar na revisão final (cadastros, usuários, sessão por obra,
 * relatórios, auditoria e paginação).
 */
class ConformidadeServiceTest extends TesteBase {

    private static final String CPF_1 = "52998224725";
    private static final String CPF_2 = "11144477735";
    private static final String CPF_3 = "12345678909";
    private static final String CNPJ_1 = "11222333000181";
    private static final String CNPJ_2 = "04252011000110";

    @Autowired
    private AutenticacaoService autenticacao;

    @Autowired
    private RelatorioService relatorios;

    @Test
    @DisplayName("CT101 - validação PIX cobre todos os tipos, inferência e erros")
    void pixCompleto() {
        assertThat(PixValidator.normalizarTipo(null)).isNull();
        assertThat(PixValidator.normalizarTipo("  ")).isNull();
        assertThat(PixValidator.normalizarTipo("cpf")).isEqualTo("CPF");
        assertThat(PixValidator.normalizarTipo("CNPJ")).isEqualTo("CNPJ");
        assertThat(PixValidator.normalizarTipo("e-mail")).isEqualTo("EMAIL");
        assertThat(PixValidator.normalizarTipo("E_MAIL")).isEqualTo("EMAIL");
        assertThat(PixValidator.normalizarTipo("telefone")).isEqualTo("TELEFONE");
        assertThat(PixValidator.normalizarTipo("celular")).isEqualTo("TELEFONE");
        assertThat(PixValidator.normalizarTipo("phone")).isEqualTo("TELEFONE");
        assertThat(PixValidator.normalizarTipo("aleatória")).isEqualTo("ALEATORIA");
        assertThat(PixValidator.normalizarTipo("chave-aleatoria")).isEqualTo("ALEATORIA");
        assertThat(PixValidator.normalizarTipo("evp")).isEqualTo("ALEATORIA");
        assertThat(PixValidator.normalizarTipo("random")).isEqualTo("ALEATORIA");
        assertThatThrownBy(() -> PixValidator.normalizarTipo("outro"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("tipo de chave PIX inválido");

        PixValidator.validar("CPF", CPF_1);
        PixValidator.validar("CNPJ", CNPJ_1);
        PixValidator.validar("EMAIL", "pix@teste.com");
        PixValidator.validar("TELEFONE", "(62) 99999-0000");
        PixValidator.validar("TELEFONE", "5562999990000");
        PixValidator.validar("TELEFONE", "556299999000");
        PixValidator.validar("ALEATORIA", "123e4567-e89b-12d3-a456-426614174000");
        PixValidator.validar(null, CPF_1);
        PixValidator.validar(null, CNPJ_1);
        PixValidator.validar(null, "pix@teste.com");
        PixValidator.validar(null, "123e4567-e89b-12d3-a456-426614174000");
        PixValidator.validar(null, "62999990000");
        PixValidator.validar("CPF", " ");
        PixValidator.validar("CPF", null);

        assertThatThrownBy(() -> PixValidator.validar("CPF", "123"))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> PixValidator.validar("CNPJ", "123"))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> PixValidator.validar("EMAIL", "invalido"))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> PixValidator.validar("TELEFONE", "123"))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> PixValidator.validar("ALEATORIA", "123"))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> PixValidator.validar(null, "texto-sem-formato"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("não foi possível identificar o tipo da chave PIX");
    }

    @Test
    @DisplayName("CT102 - obras, fornecedores e funcionários podem ser editados e reativados")
    void cadastrosCompletos() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Sessao admin = sessao(usuario(Perfil.ADMIN, a, b));

        Obra nova = obraService.criarObra(admin, "Nova", null);
        Obra editada = obraService.atualizarObra(admin, nova.getId(), "Nova editada", "Rua 10");
        assertThat(editada.getNome()).isEqualTo("Nova editada");
        assertThat(editada.getEndereco()).isEqualTo("Rua 10");
        assertThatThrownBy(() -> obraService.atualizarObra(admin, 9999L, "X", null))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> obraService.atualizarObra(admin, nova.getId(), " ", null))
                .isInstanceOf(RegraNegocioException.class);

        Fornecedor f1 = fornecedorService.criarFornecedor(admin, "Fornecedor 1",
                TipoDocumento.CNPJ, CNPJ_1, "62999990000", "f1@teste.com", "cnpj", CNPJ_1);
        Fornecedor f2 = fornecedorService.criarFornecedor(admin, "Fornecedor 2",
                TipoDocumento.CPF, CPF_1, null, null, "cpf", CPF_1);
        Fornecedor f1Editado = fornecedorService.atualizarFornecedor(admin, f1.getId(), "Fornecedor 1 editado",
                TipoDocumento.CNPJ, CNPJ_1, " 62988887777 ", " editado@teste.com ", "email", "editado@teste.com");
        assertThat(f1Editado.getNome()).isEqualTo("Fornecedor 1 editado");
        assertThat(f1Editado.getTelefone()).isEqualTo("62988887777");
        assertThat(f1Editado.getChavePix()).isEqualTo("editado@teste.com");

        assertThatThrownBy(() -> fornecedorService.atualizarFornecedor(admin, f1.getId(), " ",
                TipoDocumento.CNPJ, CNPJ_2, null, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("nome do fornecedor é obrigatório");
        assertThatThrownBy(() -> fornecedorService.atualizarFornecedor(admin, f1.getId(), "F1",
                TipoDocumento.CNPJ, "123", null, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("documento inválido");
        assertThatThrownBy(() -> fornecedorService.atualizarFornecedor(admin, f1.getId(), "F1",
                TipoDocumento.CNPJ, CPF_1, null, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("documento inválido");
        assertThatThrownBy(() -> fornecedorService.atualizarFornecedor(admin, 9999L, "F1",
                TipoDocumento.CNPJ, CNPJ_2, null, null, null, null))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> fornecedorService.criarFornecedor(admin, "Duplicado",
                TipoDocumento.CNPJ, CNPJ_1, null, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("documento já cadastrado");
        assertThatThrownBy(() -> fornecedorService.criarFornecedor(admin, "X",
                TipoDocumento.CNPJ, CNPJ_2, null, null, "invalido", "x"))
                .isInstanceOf(RegraNegocioException.class);

        fornecedorService.inativarFornecedor(admin, f2.getId());
        assertThat(fornecedorService.listarFornecedores(admin, false)).hasSize(1);
        assertThat(fornecedorService.listarFornecedores(admin, true)).hasSize(2);
        fornecedorService.reativarFornecedor(admin, f2.getId());
        assertThat(f2.getStatus()).isEqualTo(br.ueg.sgo.model.StatusUsuario.ATIVO);
        assertThatThrownBy(() -> fornecedorService.reativarFornecedor(admin, 9999L))
                .isInstanceOf(NaoEncontradoException.class);

        Funcionario func1 = funcionarioService.criarFuncionario(admin, a.getId(), "Funcionário 1",
                CPF_1, "Pedreiro", new BigDecimal("150.00"), "email", "func1@teste.com");
        Funcionario func2 = funcionarioService.criarFuncionario(admin, a.getId(), "Funcionário 2",
                CPF_2, null, null, null, null);
        Funcionario funcEditado = funcionarioService.atualizarFuncionario(admin, func1.getId(),
                "Funcionário 1 editado", CPF_3, "Mestre", new BigDecimal("200.00"),
                "telefone", "62999990000");
        assertThat(funcEditado.getNome()).isEqualTo("Funcionário 1 editado");
        assertThat(funcEditado.getCpf()).isEqualTo(CPF_3);

        assertThatThrownBy(() -> funcionarioService.atualizarFuncionario(admin, func1.getId(), " ",
                CPF_1, null, null, null, null))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> funcionarioService.atualizarFuncionario(admin, func1.getId(), "F1",
                "123", null, null, null, null))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> funcionarioService.atualizarFuncionario(admin, func1.getId(), "F1",
                CPF_2, null, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("CPF já cadastrado");
        assertThatThrownBy(() -> funcionarioService.atualizarFuncionario(admin, 9999L, "F1",
                CPF_1, null, null, null, null))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> funcionarioService.criarFuncionario(admin, a.getId(), "Duplicado",
                CPF_2, null, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("CPF já cadastrado");
        assertThatThrownBy(() -> funcionarioService.criarFuncionario(admin, 9999L, "Sem obra",
                CPF_1, null, null, null, null))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> funcionarioService.criarFuncionario(admin, a.getId(), "PIX inválido",
                CPF_1, null, null, "cpf", "123"))
                .isInstanceOf(RegraNegocioException.class);

        funcionarioService.inativarFuncionario(admin, func2.getId());
        assertThat(funcionarioService.listarFuncionarios(admin, a.getId(), true)).hasSize(1);
        funcionarioService.reativarFuncionario(admin, func2.getId());
        assertThat(func2.getStatus()).isEqualTo(br.ueg.sgo.model.StatusUsuario.ATIVO);
        assertThatThrownBy(() -> funcionarioService.reativarFuncionario(admin, 9999L))
                .isInstanceOf(NaoEncontradoException.class);

        Funcionario semPix = funcionarioService.criarFuncionario(admin, a.getId(), "Sem PIX",
                "39053344705", null, null, null);
        assertThat(semPix.getChavePix()).isNull();
    }

    @Test
    @DisplayName("CT103 - gestão de usuários, redefinição, reativação e escopo de obras")
    void usuariosCompletos() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Usuario admin = usuario(Perfil.ADMIN, a, b);
        Sessao sessaoAdmin = sessao(admin);

        String temporaria = acesso.criarUsuario(sessaoAdmin, " Novo Usuário ",
                "NOVO@TESTE.COM", Perfil.GESTOR, ids(a));
        assertThat(temporaria).startsWith("Sgo").hasSize(8);
        Usuario novo = usuarios.findByEmailIgnoreCase("novo@teste.com").orElseThrow();
        assertThat(novo.isDeveTrocarSenha()).isTrue();
        assertThat(novo.getObras()).extracting(Obra::getId).containsExactly(a.getId());

        assertThatThrownBy(() -> acesso.criarUsuario(sessaoAdmin, "Outro",
                "novo@teste.com", Perfil.GESTOR, ids(a)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("e-mail já cadastrado");
        assertThatThrownBy(() -> acesso.criarUsuario(sessaoAdmin, " ",
                "outro@teste.com", Perfil.GESTOR, ids(a)))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> acesso.criarUsuario(sessaoAdmin, "Outro",
                "outro@teste.com", Perfil.GESTOR, Set.of(9999L)))
                .isInstanceOf(NaoEncontradoException.class);

        AcessoService.UsuarioView view = acesso.atualizarUsuario(sessaoAdmin, novo.getId(),
                "Usuário Editado", "EDITADO@TESTE.COM", Perfil.FINANCEIRO, ids(b));
        assertThat(view.nome()).isEqualTo("Usuário Editado");
        assertThat(view.email()).isEqualTo("editado@teste.com");
        assertThat(view.obras()).containsExactly(b.getId());

        assertThatThrownBy(() -> acesso.atualizarUsuario(sessaoAdmin, novo.getId(),
                "Usuário", "admin@sgo.test", Perfil.FINANCEIRO, ids(b)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("e-mail já cadastrado");
        assertThatThrownBy(() -> acesso.atualizarUsuario(sessaoAdmin, novo.getId(),
                " ", "editado@teste.com", Perfil.FINANCEIRO, ids(b)))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> acesso.atualizarUsuario(sessaoAdmin, 9999L,
                "Usuário", "x@teste.com", Perfil.FINANCEIRO, ids(b)))
                .isInstanceOf(NaoEncontradoException.class);

        String redefinida = acesso.redefinirSenha(sessaoAdmin, novo.getId());
        assertThat(redefinida).startsWith("Sgo");
        assertThat(usuarios.findById(novo.getId()).orElseThrow().isDeveTrocarSenha()).isTrue();
        assertThatThrownBy(() -> acesso.redefinirSenha(sessaoAdmin, 9999L))
                .isInstanceOf(NaoEncontradoException.class);

        acesso.desativar(sessaoAdmin, novo.getId());
        assertThat(usuarios.findById(novo.getId()).orElseThrow().getStatus())
                .isEqualTo(br.ueg.sgo.model.StatusUsuario.INATIVO);
        acesso.reativar(sessaoAdmin, novo.getId());
        assertThat(usuarios.findById(novo.getId()).orElseThrow().getStatus())
                .isEqualTo(br.ueg.sgo.model.StatusUsuario.ATIVO);
        assertThatThrownBy(() -> acesso.reativar(sessaoAdmin, 9999L))
                .isInstanceOf(NaoEncontradoException.class);

        assertThatThrownBy(() -> acesso.login(null, SENHA))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("e-mail ou senha inválidos");
        assertThatThrownBy(() -> acesso.login(" ", SENHA))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> acesso.login("admin@sgo.test", null))
                .isInstanceOf(RegraNegocioException.class);

        assertThat(acesso.listar(sessaoAdmin)).hasSize(2);
        assertThat(acesso.existeObra(a.getId())).isTrue();
        assertThat(acesso.existeObra(null)).isFalse();
        assertThat(acesso.existeObra(9999L)).isFalse();

        Sessao sessaoB = acesso.sessao(admin.getId(), b.getId());
        assertThat(sessaoB.obraAtual()).isEqualTo(b.getId());
        Sessao sessaoSemObra = acesso.sessao(novo.getId(), a.getId());
        assertThat(sessaoSemObra.obraAtual()).isNull();
        assertThatThrownBy(() -> acesso.sessao(9999L))
                .isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> acesso.sessao(9999L, a.getId()))
                .isInstanceOf(AcessoNegadoException.class);

        Usuario desativado = usuarios.findById(novo.getId()).orElseThrow();
        desativado.setStatus(br.ueg.sgo.model.StatusUsuario.INATIVO);
        usuarios.save(desativado);
        assertThatThrownBy(() -> acesso.sessao(novo.getId()))
                .isInstanceOf(AcessoNegadoException.class)
                .hasMessage("conta desativada");

        assertThatThrownBy(() -> acesso.exigirPerfil(sessao(usuario(Perfil.GESTOR, a)), Perfil.ADMIN))
                .isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> acesso.exigirObra(sessao(usuario(Perfil.GESTOR, a)), b.getId()))
                .isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> acesso.exigirObra(sessao(usuario(Perfil.ADMIN, a)), null))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("CT104 - último ADMIN é protegido e a troca de senha valida confirmação e política")
    void protecaoETrocaDeSenha() {
        Obra a = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, a);
        Sessao sessaoAdmin = sessao(admin);

        assertThatThrownBy(() -> acesso.atualizarUsuario(sessaoAdmin, admin.getId(),
                admin.getNome(), admin.getEmail(), Perfil.GESTOR, ids(a)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("deve existir ao menos um ADMIN ativo");
        assertThatThrownBy(() -> acesso.desativar(sessaoAdmin, admin.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("deve existir ao menos um ADMIN ativo");

        Usuario segundo = usuario(Perfil.ADMIN, "segundo@sgo.test", a);
        AcessoService.UsuarioView rebaixado = acesso.atualizarUsuario(sessaoAdmin, segundo.getId(),
                segundo.getNome(), segundo.getEmail(), Perfil.GESTOR, ids(a));
        assertThat(rebaixado.perfil()).isEqualTo(Perfil.GESTOR);

        Usuario gestor = usuario(Perfil.GESTOR, "gestor2@sgo.test", a);
        assertThatThrownBy(() -> acesso.trocarSenha(gestor.getId(), "errada",
                "NovaSenha123", "NovaSenha123"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("senha atual incorreta");
        assertThatThrownBy(() -> acesso.trocarSenha(gestor.getId(), SENHA,
                "Curta1", "Curta1"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ao menos 8");
        assertThatThrownBy(() -> acesso.trocarSenha(gestor.getId(), SENHA,
                "SemNumero", "SemNumero"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("letra e um número");
        assertThatThrownBy(() -> acesso.trocarSenha(gestor.getId(), SENHA,
                "NovaSenha123", "OutraSenha123"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("a confirmação da senha não confere");

        acesso.trocarSenha(gestor.getId(), SENHA, "NovaSenha123", "NovaSenha123");
        assertThat(encoder.matches("NovaSenha123",
                usuarios.findById(gestor.getId()).orElseThrow().getSenhaHash())).isTrue();
        assertThat(acesso.login("gestor2@sgo.test", "NovaSenha123").usuarioId())
                .isEqualTo(gestor.getId());
        assertThatThrownBy(() -> acesso.trocarSenha(9999L, SENHA,
                "NovaSenha123", "NovaSenha123"))
                .isInstanceOf(NaoEncontradoException.class);

        String temporaria = acesso.criarUsuario(sessaoAdmin, "Primeiro Acesso",
                "primeiro@sgo.test", Perfil.GESTOR, ids(a));
        Usuario primeiro = usuarios.findByEmailIgnoreCase("primeiro@sgo.test").orElseThrow();
        acesso.trocarSenha(primeiro.getId(), null, "Primeiro123", "Primeiro123");
        assertThat(encoder.matches("Primeiro123",
                usuarios.findById(primeiro.getId()).orElseThrow().getSenhaHash())).isTrue();
        assertThat(acesso.login("primeiro@sgo.test", "Primeiro123")).isNotNull();
        assertThat(temporaria).isNotBlank();

        String terceira = acesso.redefinirSenha(sessaoAdmin, primeiro.getId());
        acesso.trocarSenha(primeiro.getId(), terceira, "Terceira123");
        assertThat(encoder.matches("Terceira123",
                usuarios.findById(primeiro.getId()).orElseThrow().getSenhaHash())).isTrue();
    }

    @Test
    @DisplayName("CT105 - sessão opaca guarda a obra, expira e pode ser encerrada")
    void sessoesCompletas() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Usuario usuario = usuario(Perfil.GESTOR, a, b);
        Sessao sessao = sessao(usuario);

        AutenticacaoService.RegistroSessao registro = autenticacao.abrir(sessao);
        assertThat(registro.token()).hasSize(64);
        assertThat(registro.csrfToken()).hasSize(64);
        assertThat(autenticacao.duracaoHoras()).isPositive();
        assertThat(autenticacao.resolver(null)).isEmpty();
        assertThat(autenticacao.resolver(" ")).isEmpty();
        assertThat(autenticacao.resolver("inexistente")).isEmpty();

        AutenticacaoService.SessaoResolvida resolvida =
                autenticacao.resolver(registro.token()).orElseThrow();
        assertThat(resolvida.sessao().usuarioId()).isEqualTo(usuario.getId());
        assertThat(resolvida.csrfToken()).isEqualTo(registro.csrfToken());

        assertThat(autenticacao.definirObra(registro.token(), b.getId()).obraAtual())
                .isEqualTo(b.getId());
        assertThatThrownBy(() -> autenticacao.definirObra(registro.token(), 9999L))
                .isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> autenticacao.definirObra("inexistente", a.getId()))
                .isInstanceOf(AcessoNegadoException.class);

        AutenticacaoService.RegistroSessao expirada = autenticacao.abrir(sessao);
        jdbc.update("update sessao set expira_em = ? where token = ?",
                LocalDateTime.now().minusHours(1), expirada.token());
        assertThat(autenticacao.resolver(expirada.token())).isEmpty();
        assertThatThrownBy(() -> autenticacao.definirObra(expirada.token(), a.getId()))
                .isInstanceOf(AcessoNegadoException.class);

        AutenticacaoService.RegistroSessao inativo = autenticacao.abrir(sessao);
        usuario.setStatus(br.ueg.sgo.model.StatusUsuario.INATIVO);
        usuarios.save(usuario);
        assertThat(autenticacao.resolver(inativo.token())).isEmpty();

        autenticacao.encerrar(registro.token());
        assertThat(autenticacao.resolver(registro.token())).isEmpty();
        autenticacao.encerrar(null);
        autenticacao.encerrar(" ");
        autenticacao.encerrar("inexistente");

        Usuario outro = usuario(Perfil.GESTOR, "outro2@sgo.test", a);
        AutenticacaoService.RegistroSessao registroOutro = autenticacao.abrir(sessao(outro));
        assertThat(autenticacao.resolver(registroOutro.token())).isPresent();
        autenticacao.encerrarSessoesDoUsuario(outro.getId());
        assertThat(autenticacao.resolver(registroOutro.token())).isEmpty();
    }

    @Test
    @DisplayName("CT106 - relatórios em PDF cobrem pedido, ordem, prestação e diárias")
    void relatoriosCompletos() {
        Obra a = obra("Obra Relatórios");
        Usuario admin = usuario(Perfil.ADMIN, a);
        Sessao sessao = sessao(admin);
        Fornecedor fornecedor = fornecedor("Fornecedor Relatório", CNPJ_1);

        PedidoOrcamento pedido = pedidoService.criarPedido(sessao, a.getId(),
                DestinatarioTipo.FORNECEDOR, fornecedor.getId(), null, null,
                List.of(new PedidoService.ItemPedido("Cimento", BigDecimal.TEN, null, null),
                        new PedidoService.ItemPedido("Areia", BigDecimal.ONE, "M3", "Lavada")));
        assertThat(relatorios.pedido(pedido, "usuario-teste")).startsWith("%PDF".getBytes());
        assertThat(relatorios.pedido(pedido, null)).startsWith("%PDF".getBytes());

        OrdemCompra ordem = ordemService.criarOrdem(sessao, a.getId(), pedido.getId(), null,
                new BigDecimal("500.00"), null, null);
        assertThat(relatorios.ordemCompra(ordem)).startsWith("%PDF".getBytes());
        assertThat(relatorios.ordemCompra(ordem, "usuario-teste")).startsWith("%PDF".getBytes());

        PedidoOrcamento avulso = pedidoService.criarPedido(sessao, a.getId(),
                DestinatarioTipo.AVULSO, null, "Destino Avulso", "62999990000",
                List.of(new PedidoService.ItemPedido("Serviço", BigDecimal.ONE, "UN", null)));
        assertThat(relatorios.pedido(avulso, "usuario")).startsWith("%PDF".getBytes());

        Prestacao prestacao = prestacaoService.abrir(sessao, a.getId(), "Prestação Teste",
                LocalDate.now(), new BigDecimal("1000.00"));
        prestacaoService.lancar(sessao, prestacao.getId(), "Alimentação", LocalDate.now(),
                new BigDecimal("100.00"), CategoriaDespesa.ALIMENTACAO, null, null);
        prestacaoService.lancar(sessao, prestacao.getId(), "Material", LocalDate.now(),
                new BigDecimal("250.00"), CategoriaDespesa.MATERIAL, null, null);
        Prestacao carregada = prestacaoService.buscar(sessao, prestacao.getId());
        prestacaoService.anexar(sessao, prestacao.getId(), 1, "/tmp/cupom.pdf");
        prestacaoService.anexar(sessao, prestacao.getId(), 2, "/tmp/foto.jpg", "image/jpeg", 123L);
        Prestacao comAnexo = prestacaoService.buscar(sessao, prestacao.getId());
        PrestacaoService.Resumo resumo = prestacaoService.resumo(sessao, prestacao.getId());
        assertThat(relatorios.prestacao(carregada, resumo)).startsWith("%PDF".getBytes());
        assertThat(relatorios.prestacao(comAnexo, resumo, "usuario-teste")).startsWith("%PDF".getBytes());

        Funcionario funcionario = funcionario(a, CPF_2);
        DiariaService.ResultadoLancamento d1 = diariaService.lancar(sessao, funcionario.getId(),
                LocalDate.now().minusDays(1), new BigDecimal("150.00"), BigDecimal.ZERO, "Dia 1");
        DiariaService.ResultadoLancamento d2 = diariaService.lancar(sessao, funcionario.getId(),
                LocalDate.now(), new BigDecimal("150.00"), new BigDecimal("25.00"), null);
        assertThat(relatorios.diarias(funcionario, List.of(d1.diaria(), d2.diaria()),
                LocalDate.now().minusDays(1), LocalDate.now(), "usuario-teste"))
                .startsWith("%PDF".getBytes());
    }

    @Test
    @DisplayName("CT107 - paginação e cabeçalhos HTTP")
    void paginacaoCompleta() {
        List<Integer> itens = IntStream.rangeClosed(1, 25).boxed().toList();
        Pagina<Integer> primeira = Paginacao.paginar(itens, null, null);
        assertThat(primeira.itens()).hasSize(20);
        assertThat(primeira.total()).isEqualTo(25);
        assertThat(primeira.pagina()).isZero();
        assertThat(primeira.tamanho()).isEqualTo(Paginacao.TAMANHO_PADRAO);

        Pagina<Integer> segunda = Paginacao.paginar(itens, 1, 10);
        assertThat(segunda.itens()).containsExactly(11, 12, 13, 14, 15, 16, 17, 18, 19, 20);
        assertThat(Paginacao.paginar(itens, -1, 1000).tamanho()).isEqualTo(100);
        assertThat(Paginacao.paginar(itens, 99, 10).itens()).isEmpty();
        assertThat(Paginacao.paginar(itens, 0, 0).tamanho()).isEqualTo(20);
        assertThat(Paginacao.fatiar(itens, 2, 10)).containsExactly(21, 22, 23, 24, 25);

        MockHttpServletResponse response = new MockHttpServletResponse();
        Paginacao.cabecalhos(response, segunda);
        assertThat(response.getHeader("X-Total-Count")).isEqualTo("25");
        assertThat(response.getHeader("X-Page")).isEqualTo("1");
        assertThat(response.getHeader("X-Page-Size")).isEqualTo("10");
        assertThat(response.getHeader("X-Total-Pages")).isEqualTo("3");

        MockHttpServletResponse vazio = new MockHttpServletResponse();
        Paginacao.cabecalhos(vazio, Paginacao.paginar(List.of(), 0, 20));
        assertThat(vazio.getHeader("X-Total-Pages")).isEqualTo("0");
    }

    @Test
    @DisplayName("CT108 - listagens, buscas, anexos e fluxos não encontrados")
    void fluxosAuxiliares() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Usuario admin = usuario(Perfil.ADMIN, a, b);
        Sessao sessao = sessao(admin);
        Fornecedor fornecedor = fornecedor("Fornecedor Auxiliar", CNPJ_1);

        PedidoOrcamento pedido = pedidoService.criarPedido(sessao, a.getId(),
                DestinatarioTipo.FORNECEDOR, fornecedor.getId(), null, null,
                List.of(new PedidoService.ItemPedido("Item", BigDecimal.ONE, "UN", null)));
        OrdemCompra ordem = ordemService.criarOrdem(sessao, a.getId(), null,
                fornecedor.getId(), new BigDecimal("10.00"), null, null);

        assertThat(pedidoService.listarPedidos(sessao, a.getId()))
                .extracting(PedidoOrcamento::getId).containsExactly(pedido.getId());
        assertThat(pedidoService.listarPedidos(sessao, null))
                .extracting(PedidoOrcamento::getId).containsExactly(pedido.getId());
        assertThat(ordemService.listarOrdens(sessao, null))
                .extracting(OrdemCompra::getId).containsExactly(ordem.getId());
        assertThat(pedidoService.buscarPedido(sessao, pedido.getId()).getId())
                .isEqualTo(pedido.getId());
        assertThat(ordemService.buscarOrdem(sessao, ordem.getId()).getId())
                .isEqualTo(ordem.getId());
        assertThatThrownBy(() -> pedidoService.buscarPedido(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> ordemService.buscarOrdem(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> ordemService.criarOrdem(sessao, b.getId(), pedido.getId(),
                null, new BigDecimal("10.00"), null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("o pedido pertence a outra obra");

        Prestacao prestacao = prestacaoService.abrir(sessao, a.getId(), "Prestação Auxiliar",
                LocalDate.now(), BigDecimal.ZERO);
        prestacaoService.lancar(sessao, prestacao.getId(), "Despesa", LocalDate.now(),
                new BigDecimal("10.00"), CategoriaDespesa.OUTRO, null, null);
        assertThat(prestacaoService.listar(sessao, a.getId())).hasSize(1);
        assertThat(prestacaoService.listar(sessao, null)).hasSize(1);
        assertThat(prestacaoService.buscar(sessao, prestacao.getId()).getTitulo())
                .isEqualTo("Prestação Auxiliar");
        prestacaoService.anexar(sessao, prestacao.getId(), 1, "/tmp/aux.pdf");
        assertThatThrownBy(() -> prestacaoService.anexar(sessao, prestacao.getId(),
                99, "/tmp/inexistente.pdf"))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> prestacaoService.anexar(sessao, 9999L,
                1, "/tmp/inexistente.pdf"))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> prestacaoService.buscar(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> prestacaoService.resumo(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> prestacaoService.abrir(sessao, 9999L, "X",
                LocalDate.now(), BigDecimal.ONE))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> prestacaoService.lancar(sessao, 9999L, "X",
                LocalDate.now(), BigDecimal.ONE, CategoriaDespesa.OUTRO, null, null))
                .isInstanceOf(NaoEncontradoException.class);

        assertThatThrownBy(() -> diariaService.buscarFuncionario(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> diariaService.abertas(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> diariaService.fechar(sessao, 9999L,
                LocalDate.now(), LocalDate.now()))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> diariaService.reabrir(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> diariaService.editar(sessao, 9999L,
                BigDecimal.ONE, BigDecimal.ZERO, null))
                .isInstanceOf(NaoEncontradoException.class);
    }

    @Test
    @DisplayName("CT-IMP-114 - auditoria cobre diária, pedido, ordem, pagamento e prestação")
    void auditoriaCompleta() {
        Obra obra = obra("Obra Auditoria");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Sessao sessao = sessao(admin);
        Funcionario funcionario = funcionario(obra);
        Fornecedor fornecedor = fornecedor("Fornecedor Auditoria", CNPJ_1);

        var lancamento = diariaService.lancar(sessao, funcionario.getId(),
                LocalDate.now().minusDays(1), null, BigDecimal.ZERO, null);
        Long diariaId = lancamento.diaria().getId();
        assertThat(contarAuditoria("DIARIA", diariaId, "criado")).isEqualTo(1);

        diariaService.editar(sessao, diariaId, null, null, "Observação auditada");
        assertThat(contarAuditoria("DIARIA", diariaId, "observacao")).isEqualTo(1);

        var pagamentoDiaria = diariaService.fechar(sessao, funcionario.getId(),
                LocalDate.now().minusDays(2), LocalDate.now());
        pagamentoService.pagar(sessao, pagamentoDiaria.getId());
        assertThat(contarAuditoria("DIARIA", diariaId, "status")).isEqualTo(2);
        assertThat(contarAuditoria("PAGAMENTO", pagamentoDiaria.getId(), "status")).isEqualTo(1);

        PedidoOrcamento pedido = pedidoService.criarPedido(sessao, obra.getId(),
                DestinatarioTipo.FORNECEDOR, fornecedor.getId(), null, null,
                List.of(new PedidoService.ItemPedido("Cimento", BigDecimal.ONE, "SC", null)));
        assertThat(contarAuditoria("PEDIDO", pedido.getId(), "criado")).isEqualTo(1);

        OrdemCompra ordem = ordemService.criarOrdem(sessao, obra.getId(), pedido.getId(),
                null, new BigDecimal("100.00"), null, null);
        assertThat(contarAuditoria("ORDEM", ordem.getId(), "criado")).isEqualTo(1);
        assertThat(contarAuditoria("PEDIDO", pedido.getId(), "status")).isEqualTo(1);

        var pagamentoOrdem = ordemService.aprovar(sessao, ordem.getId());
        assertThat(contarAuditoria("PAGAMENTO", pagamentoOrdem.getId(), "criado")).isEqualTo(1);
        ordemService.trocarAnexo(sessao, ordem.getId(), "/tmp/ordem.pdf", "application/pdf");
        assertThat(contarAuditoria("ORDEM", ordem.getId(), "anexo")).isEqualTo(1);
        ordemService.cancelar(sessao, ordem.getId());
        assertThat(contarAuditoria("PAGAMENTO", pagamentoOrdem.getId(), "status")).isEqualTo(1);

        Prestacao prestacao = prestacaoService.abrir(sessao, obra.getId(), "Prestação auditada",
                LocalDate.now(), new BigDecimal("500.00"));
        assertThat(contarAuditoria("PRESTACAO", prestacao.getId(), "criado")).isEqualTo(1);
        var despesa = prestacaoService.lancar(sessao, prestacao.getId(), "Material",
                LocalDate.now().minusDays(1), new BigDecimal("10.00"),
                CategoriaDespesa.MATERIAL, null, null);
        assertThat(contarAuditoria("PRESTACAO", prestacao.getId(), "lancamento")).isEqualTo(1);
        prestacaoService.anexar(sessao, prestacao.getId(), despesa.getNumero(),
                "/tmp/cupom.pdf", "application/pdf", 10L);
        assertThat(contarAuditoria("PRESTACAO", prestacao.getId(), "anexo")).isEqualTo(1);
        prestacaoService.excluir(sessao, prestacao.getId(), despesa.getNumero());
        assertThat(contarAuditoria("PRESTACAO", prestacao.getId(), "lancamento")).isEqualTo(2);
    }

    private long contarAuditoria(String entidade, Long entidadeId, String campo) {
        return jdbc.queryForObject("""
                select count(*) from auditoria
                 where entidade = ? and entidade_id = ? and campo = ?
                """, Long.class, entidade, entidadeId, campo);
    }
}
