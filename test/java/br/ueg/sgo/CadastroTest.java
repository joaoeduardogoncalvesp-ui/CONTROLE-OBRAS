package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.StatusObra;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.model.TipoDocumento;
import br.ueg.sgo.service.DocumentoValidator;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CadastroTest extends TesteBase {

    private static final String CPF_VALIDO = "52998224725";
    private static final String CNPJ_VALIDO = "11222333000181";

    @Test
    @DisplayName("CT93 - validação de CPF e CNPJ cobre formatos e dígitos verificadores")
    void validaDocumentos() {
        assertThat(DocumentoValidator.cpfValido(CPF_VALIDO)).isTrue();
        assertThat(DocumentoValidator.cpfValido("529.982.247-25")).isTrue();
        assertThat(DocumentoValidator.cpfValido("52998224724")).isFalse();
        assertThat(DocumentoValidator.cpfValido("11111111111")).isFalse();
        assertThat(DocumentoValidator.cpfValido("123")).isFalse();
        assertThat(DocumentoValidator.cpfValido(null)).isFalse();

        assertThat(DocumentoValidator.cnpjValido(CNPJ_VALIDO)).isTrue();
        assertThat(DocumentoValidator.cnpjValido("11.222.333/0001-81")).isTrue();
        assertThat(DocumentoValidator.cnpjValido("11222333000182")).isFalse();
        assertThat(DocumentoValidator.cnpjValido("00000000000000")).isFalse();
        assertThat(DocumentoValidator.cnpjValido("123")).isFalse();
        assertThat(DocumentoValidator.cnpjValido(null)).isFalse();
    }

    @Test
    @DisplayName("CT94 - ADMIN cria obra e vê apenas as obras do seu escopo")
    void obraEEscopo() {
        Obra a = obra("Obra A");
        obra("Obra B");
        Usuario admin = usuario(Perfil.ADMIN, a);
        Sessao sessao = sessao(admin);

        Obra nova = obraService.criarObra(sessao, "  Obra C  ", "Rua 1");

        assertThat(nova.getNome()).isEqualTo("Obra C");
        assertThat(obraService.listarObras(sessao)).extracting(Obra::getNome)
                .containsExactly("Obra A", "Obra B", "Obra C");
    }

    @Test
    @DisplayName("CT95 - criação de obra exige ADMIN e nome")
    void obraValidacoes() {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario admin = usuario(Perfil.ADMIN, obra);

        assertThatThrownBy(() -> obraService.criarObra(sessao(gestor), "Obra X", null))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);
        assertThatThrownBy(() -> obraService.criarObra(sessao(admin), "  ", null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("nome da obra é obrigatório");
    }

    @Test
    @DisplayName("exclusão de obra remove o cadastro e os vínculos de acesso dos usuários")
    void excluirObra() {
        Obra obra = obra("Obra A");
        Obra outra = obra("Obra B");
        Usuario admin = usuario(Perfil.ADMIN, obra, outra);
        Sessao sessao = sessao(admin);

        obraService.excluirObra(sessao, obra.getId());

        assertThat(obras.existsById(obra.getId())).isFalse();
        assertThat(obraService.listarObras(sessao)).extracting(Obra::getId)
                .containsExactly(outra.getId());
        assertThat(usuarios.findById(admin.getId()).orElseThrow().getObras())
                .extracting(Obra::getId).containsExactly(outra.getId());
    }

    @Test
    @DisplayName("exclusão de obra com dados vinculados é bloqueada")
    void excluirObraComDados() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Sessao sessao = sessao(admin);
        funcionario(obra);

        assertThatThrownBy(() -> obraService.excluirObra(sessao, obra.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("dados vinculados");
        assertThat(obras.existsById(obra.getId())).isTrue();
    }

    @Test
    @DisplayName("exclusão de obra exige ADMIN e obra existente")
    void excluirObraValidacoes() {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario admin = usuario(Perfil.ADMIN, obra);

        assertThatThrownBy(() -> obraService.excluirObra(sessao(gestor), obra.getId()))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);
        assertThatThrownBy(() -> obraService.excluirObra(sessao(admin), 9999L))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("obra não encontrada");
    }

    @Test
    @DisplayName("obra pode ser inativada e reativada sem perder o cadastro")
    void inativarReativarObra() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Sessao sessao = sessao(admin);

        obraService.inativarObra(sessao, obra.getId());

        assertThat(obras.findById(obra.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusObra.INATIVA);
        assertThat(obraService.listarObras(sessao)).isEmpty();
        assertThat(obraService.listarObras(sessao, true)).extracting(Obra::getId)
                .containsExactly(obra.getId());
        assertThat(sessao(admin).obras()).doesNotContain(obra.getId());

        obraService.reativarObra(sessao, obra.getId());

        assertThat(obras.findById(obra.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusObra.ATIVA);
        assertThat(obraService.listarObras(sessao)).extracting(Obra::getId)
                .containsExactly(obra.getId());
    }

    @Test
    @DisplayName("inativação de obra exige ADMIN e obra existente")
    void inativarObraValidacoes() {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario admin = usuario(Perfil.ADMIN, obra);

        assertThatThrownBy(() -> obraService.inativarObra(sessao(gestor), obra.getId()))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);
        assertThatThrownBy(() -> obraService.inativarObra(sessao(admin), 9999L))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("obra não encontrada");
    }

    @Test
    @DisplayName("CT96 - funcionário é criado com CPF normalizado e pode ser inativado")
    void funcionario() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Sessao sessao = sessao(admin);

        Funcionario funcionario = funcionarioService.criarFuncionario(sessao, obra.getId(), "José",
                "529.982.247-25", "Pedreiro", new BigDecimal("180.00"), "pix@jose.test");

        assertThat(funcionario.getCpf()).isEqualTo(CPF_VALIDO);
        assertThat(funcionario.getStatus()).isEqualTo(StatusUsuario.ATIVO);
        assertThat(funcionarioService.listarFuncionarios(sessao, obra.getId(), true)).hasSize(1);

        funcionarioService.inativarFuncionario(sessao, funcionario.getId());

        assertThat(funcionarioService.listarFuncionarios(sessao, obra.getId(), true)).isEmpty();
        assertThat(funcionarioService.listarFuncionarios(sessao, obra.getId(), false)).hasSize(1);
    }

    @Test
    @DisplayName("CT97 - cadastro de funcionário valida campos, CPF, perfil e obra")
    void funcionarioValidacoes() {
        Obra obra = obra("Obra A");
        Obra outra = obra("Obra B");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Sessao sessao = sessao(admin);

        assertThatThrownBy(() -> funcionarioService.criarFuncionario(sessao(gestor), obra.getId(), "Ana",
                CPF_VALIDO, "Pedreira", BigDecimal.TEN, null))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);

        assertThatThrownBy(() -> funcionarioService.criarFuncionario(sessao, obra.getId(), "  ",
                CPF_VALIDO, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("nome e CPF são obrigatórios");

        assertThatThrownBy(() -> funcionarioService.criarFuncionario(sessao, obra.getId(), "Ana",
                "123", null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("CPF inválido");

        assertThatThrownBy(() -> funcionarioService.criarFuncionario(sessao(gestor), outra.getId(), "Ana",
                CPF_VALIDO, null, null, null))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);

        assertThatThrownBy(() -> funcionarioService.inativarFuncionario(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
    }

    @Test
    @DisplayName("CT98 - fornecedor aceita CPF ou CNPJ e pode ser inativado")
    void fornecedor() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Sessao sessao = sessao(admin);

        Fornecedor cnpj = fornecedorService.criarFornecedor(sessao, "Depósito Central",
                TipoDocumento.CNPJ, "11.222.333/0001-81", "62999990000",
                "deposito@teste.com", "CNPJ", CNPJ_VALIDO);
        Fornecedor cpf = fornecedorService.criarFornecedor(sessao, "José",
                TipoDocumento.CPF, CPF_VALIDO, null, null, null, null);

        assertThat(cnpj.getDocumento()).isEqualTo(CNPJ_VALIDO);
        assertThat(cpf.getDocumento()).isEqualTo(CPF_VALIDO);
        assertThat(fornecedorService.listarFornecedores(sessao)).hasSize(2);

        fornecedorService.inativarFornecedor(sessao, cnpj.getId());

        assertThat(fornecedorService.listarFornecedores(sessao)).hasSize(1);
        assertThatThrownBy(() -> fornecedorService.inativarFornecedor(sessao, 9999L))
                .isInstanceOf(NaoEncontradoException.class);
    }

    @Test
    @DisplayName("CT-IMP-91 - fornecedor guarda e atualiza o nome do contato")
    void fornecedorContato() {
        Obra obra = obra("Obra A");
        Sessao sessao = sessao(usuario(Perfil.ADMIN, obra));

        Fornecedor fornecedor = fornecedorService.criarFornecedor(sessao, "Depósito Central",
                TipoDocumento.CNPJ, CNPJ_VALIDO, "62999990000", "deposito@teste.com",
                "CNPJ", CNPJ_VALIDO, "João Contato");

        assertThat(fornecedor.getContato()).isEqualTo("João Contato");

        Fornecedor atualizado = fornecedorService.atualizarFornecedor(sessao, fornecedor.getId(),
                "Depósito Central", TipoDocumento.CNPJ, CNPJ_VALIDO, "62999990000",
                "deposito@teste.com", "CNPJ", CNPJ_VALIDO, "Maria Contato");

        assertThat(atualizado.getContato()).isEqualTo("Maria Contato");
    }

    @Test
    @DisplayName("CT99 - fornecedor com documento inválido ou perfil sem permissão é recusado")
    void fornecedorValidacoes() {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario admin = usuario(Perfil.ADMIN, obra);

        assertThatThrownBy(() -> fornecedorService.criarFornecedor(sessao(gestor), "X",
                TipoDocumento.CNPJ, CNPJ_VALIDO, null, null, null, null))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);

        assertThatThrownBy(() -> fornecedorService.criarFornecedor(sessao(admin), "X",
                TipoDocumento.CNPJ, "123", null, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("documento inválido");

        assertThatThrownBy(() -> fornecedorService.criarFornecedor(sessao(admin), "X",
                TipoDocumento.CPF, null, null, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("documento inválido");
    }

    @Test
    @DisplayName("CT100 - listagem de funcionários exige acesso à obra")
    void listagemExigeObra() {
        Obra obra = obra("Obra A");
        Obra outra = obra("Obra B");
        Usuario gestor = usuario(Perfil.GESTOR, obra);

        assertThatThrownBy(() -> funcionarioService.listarFuncionarios(sessao(gestor), outra.getId(), true))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);
    }

    @Test
    @DisplayName("CT101 - ADMIN exclui funcionário sem diárias")
    void excluirFuncionarioSemDiarias() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Funcionario funcionario = funcionario(obra);

        funcionarioService.excluirFuncionario(sessao(admin), funcionario.getId());

        assertThat(funcionarios.existsById(funcionario.getId())).isFalse();
    }

    @Test
    @DisplayName("CT102 - exclusão de funcionário com diárias é bloqueada")
    void excluirFuncionarioComDiarias() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Sessao sessao = sessao(admin);
        Funcionario funcionario = funcionario(obra);
        diariaService.lancar(sessao, funcionario.getId(), LocalDate.now().minusDays(1),
                new BigDecimal("150.00"), BigDecimal.ZERO, null);

        assertThatThrownBy(() -> funcionarioService.excluirFuncionario(sessao, funcionario.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("funcionário possui diárias vinculadas e não pode ser excluído");
        assertThat(funcionarios.existsById(funcionario.getId())).isTrue();
    }

    @Test
    @DisplayName("CT103 - exclusão de funcionário exige ADMIN e funcionário existente")
    void excluirFuncionarioValidacoes() {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Funcionario funcionario = funcionario(obra);

        assertThatThrownBy(() -> funcionarioService.excluirFuncionario(sessao(gestor), funcionario.getId()))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);
        assertThatThrownBy(() -> funcionarioService.excluirFuncionario(sessao(admin), 9999L))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("funcionário não encontrado");
    }

    @Test
    @DisplayName("CT104 - ADMIN exclui fornecedor sem pedidos ou ordens")
    void excluirFornecedorSemVinculos() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", CNPJ_VALIDO);

        fornecedorService.excluirFornecedor(sessao(admin), fornecedor.getId());

        assertThat(fornecedores.existsById(fornecedor.getId())).isFalse();
    }

    @Test
    @DisplayName("CT105 - exclusão de fornecedor com ordem vinculada é bloqueada")
    void excluirFornecedorComOrdem() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", CNPJ_VALIDO);
        ordemService.criarOrdem(almoxarifado(obra), obra.getId(), null, fornecedor.getId(),
                new BigDecimal("100.00"), null, null);

        assertThatThrownBy(() -> fornecedorService.excluirFornecedor(sessao(admin), fornecedor.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("fornecedor possui pedidos ou ordens vinculados e não pode ser excluído");
        assertThat(fornecedores.existsById(fornecedor.getId())).isTrue();
    }

    @Test
    @DisplayName("CT106 - exclusão de fornecedor exige ADMIN e fornecedor existente")
    void excluirFornecedorValidacoes() {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", CNPJ_VALIDO);

        assertThatThrownBy(() -> fornecedorService.excluirFornecedor(sessao(gestor), fornecedor.getId()))
                .isInstanceOf(br.ueg.sgo.exception.AcessoNegadoException.class);
        assertThatThrownBy(() -> fornecedorService.excluirFornecedor(sessao(admin), 9999L))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessage("fornecedor não encontrado");
    }

    @Test
    @DisplayName("CT107 - funcionário guarda o telefone informado e o limpa quando vazio")
    void funcionarioComTelefone() {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        Sessao sessao = sessao(admin);

        Funcionario funcionario = funcionarioService.criarFuncionario(sessao, obra.getId(), "Maria",
                "11144477735", "Servente", "(62) 99999-0000", new BigDecimal("120.00"), null, null);
        assertThat(funcionario.getTelefone()).isEqualTo("(62) 99999-0000");

        Funcionario editado = funcionarioService.atualizarFuncionario(sessao, funcionario.getId(),
                "Maria", "11144477735", "Servente", "   ", new BigDecimal("130.00"), null, null);
        assertThat(editado.getTelefone()).isNull();
    }
}
