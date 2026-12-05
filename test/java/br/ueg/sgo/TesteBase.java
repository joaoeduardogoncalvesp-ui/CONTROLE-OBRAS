package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.model.TipoDocumento;
import br.ueg.sgo.repository.AuditoriaRepository;
import br.ueg.sgo.repository.DiariaRepository;
import br.ueg.sgo.repository.FerramentaRepository;
import br.ueg.sgo.repository.FerramentaObraRepository;
import br.ueg.sgo.repository.FornecedorRepository;
import br.ueg.sgo.repository.FuncionarioRepository;
import br.ueg.sgo.repository.GastoRepository;
import br.ueg.sgo.repository.LancamentoRepository;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.repository.OrdemRepository;
import br.ueg.sgo.repository.PagamentoRepository;
import br.ueg.sgo.repository.PedidoRepository;
import br.ueg.sgo.repository.PrestacaoRepository;
import br.ueg.sgo.repository.SequenciaRepository;
import br.ueg.sgo.repository.SessaoAtivaRepository;
import br.ueg.sgo.repository.UsuarioRepository;
import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.service.DiariaService;
import br.ueg.sgo.service.FerramentaService;
import br.ueg.sgo.service.GastoService;
import br.ueg.sgo.service.LocacaoFerramentaService;
import br.ueg.sgo.service.PagamentoService;
import br.ueg.sgo.service.PrestacaoService;
import br.ueg.sgo.service.SequenciaService;
import br.ueg.sgo.service.AcessoService;
import br.ueg.sgo.service.AutenticacaoService;
import br.ueg.sgo.service.AnexoService;
import br.ueg.sgo.service.DocumentoValidator;
import br.ueg.sgo.service.ExportacaoService;
import br.ueg.sgo.service.Paginacao;
import br.ueg.sgo.service.Pagina;
import br.ueg.sgo.service.PixValidator;
import br.ueg.sgo.service.RelatorioService;
import br.ueg.sgo.service.ObraService;
import br.ueg.sgo.service.FuncionarioService;
import br.ueg.sgo.service.FornecedorService;
import br.ueg.sgo.service.PedidoService;
import br.ueg.sgo.service.OrdemService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.Set;

@SpringBootTest
@ActiveProfiles("test")
abstract class TesteBase {

    protected static final String SENHA = "Senha123";

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected PasswordEncoder encoder;
    @Autowired protected AcessoService acesso;
    @Autowired protected ObraService obraService;
    @Autowired protected FuncionarioService funcionarioService;
    @Autowired protected FornecedorService fornecedorService;
    @Autowired protected DiariaService diariaService;
    @Autowired protected PagamentoService pagamentoService;
    @Autowired protected PedidoService pedidoService;
    @Autowired protected OrdemService ordemService;
    @Autowired protected PrestacaoService prestacaoService;
    @Autowired protected FerramentaService ferramentaService;
    @Autowired protected LocacaoFerramentaService locacaoFerramentaService;
    @Autowired protected GastoService gastoService;
    @Autowired protected UsuarioRepository usuarios;
    @Autowired protected ObraRepository obras;
    @Autowired protected FuncionarioRepository funcionarios;
    @Autowired protected FornecedorRepository fornecedores;

    @BeforeEach
    void limparBanco() {
        jdbc.execute("delete from anexo");
        jdbc.execute("delete from auditoria");
        jdbc.execute("delete from gasto");
        jdbc.execute("delete from diaria");
        jdbc.execute("delete from pagamento");
        jdbc.execute("delete from ordem_compra");
        jdbc.execute("delete from pedido_item");
        jdbc.execute("delete from pedido_orcamento");
        jdbc.execute("delete from prestacao_lancamento");
        jdbc.execute("delete from prestacao");
        jdbc.execute("delete from categoria_despesa");
        jdbc.execute("delete from locacao_ferramenta");
        jdbc.execute("delete from ferramenta_obra");
        jdbc.execute("delete from ferramenta");
        jdbc.execute("delete from fornecedor_obra");
        jdbc.execute("delete from fornecedor");
        jdbc.execute("delete from funcionario");
        jdbc.execute("delete from sessao");
        jdbc.execute("delete from usuario_permissao");
        jdbc.execute("delete from usuario_obra");
        jdbc.execute("delete from usuario");
        jdbc.execute("delete from obra");
        jdbc.execute("update sequencia set valor = 0");
    }

    protected Obra obra(String nome) {
        return obras.save(new Obra(nome, "Endereço " + nome));
    }

    protected Usuario usuario(Perfil perfil, Obra... obrasPermitidas) {
        return usuario(perfil, perfil.name().toLowerCase() + "@sgo.test", obrasPermitidas);
    }

    protected Usuario usuario(Perfil perfil, String email, Obra... obrasPermitidas) {
        return usuarios.findByEmailIgnoreCase(email).map(existente -> {
            for (Obra obra : obrasPermitidas) {
                existente.getObras().add(obra);
            }
            return usuarios.save(existente);
        }).orElseGet(() -> {
            Usuario usuario = new Usuario(perfil.name(), email,
                    encoder.encode(SENHA), perfil);
            usuario.setStatus(StatusUsuario.ATIVO);
            usuario.setDeveTrocarSenha(false);
            for (Obra obra : obrasPermitidas) {
                usuario.getObras().add(obra);
            }
            return usuarios.save(usuario);
        });
    }

    protected Sessao sessao(Usuario usuario) {
        return acesso.sessao(usuario.getId());
    }

    protected Usuario usuarioComPermissoes(String email, Set<Permissao> permissoes, Obra... obrasPermitidas) {
        Usuario usuario = new Usuario("Usuário " + email, email,
                encoder.encode(SENHA), Perfil.USUARIO);
        usuario.setStatus(StatusUsuario.ATIVO);
        usuario.setDeveTrocarSenha(false);
        usuario.getPermissoes().addAll(permissoes);
        for (Obra obra : obrasPermitidas) {
            usuario.getObras().add(obra);
        }
        return usuarios.save(usuario);
    }

    protected Funcionario funcionario(Obra obra) {
        return funcionario(obra, "52998224725");
    }

    protected Funcionario funcionario(Obra obra, String cpf) {
        Funcionario funcionario = new Funcionario();
        funcionario.setObra(obra);
        funcionario.setNome("Funcionário " + obra.getNome() + " " + cpf);
        funcionario.setCpf(cpf);
        funcionario.setFuncao("Pedreiro");
        funcionario.setValorDiaria(new BigDecimal("150.00"));
        funcionario.setChavePix("pix@obra.test");
        funcionario.setStatus(StatusUsuario.ATIVO);
        return funcionarios.save(funcionario);
    }

    protected Fornecedor fornecedor(String nome, String documento) {
        Fornecedor fornecedor = new Fornecedor();
        fornecedor.setNome(nome);
        fornecedor.setTipoDocumento(TipoDocumento.CNPJ);
        fornecedor.setDocumento(documento);
        fornecedor.setTelefone("62999990000");
        fornecedor.setEmail(nome.toLowerCase().replace(" ", "") + "@fornecedor.test");
        fornecedor.setChavePix("cnpj-pix");
        fornecedor.setStatus(StatusUsuario.ATIVO);
        return fornecedores.save(fornecedor);
    }

    protected Sessao admin() {
        return sessao(usuario(Perfil.ADMIN));
    }

    protected Sessao gestor(Obra obra) {
        return sessao(usuario(Perfil.GESTOR, obra));
    }

    protected Sessao financeiro(Obra obra) {
        return sessao(usuario(Perfil.FINANCEIRO, obra));
    }

    protected Sessao almoxarifado(Obra obra) {
        return sessao(usuario(Perfil.ALMOXARIFADO, obra));
    }

    protected static Set<Long> ids(Obra... valores) {
        Set<Long> ids = new java.util.LinkedHashSet<>();
        for (Obra obra : valores) {
            ids.add(obra.getId());
        }
        return ids;
    }
}
