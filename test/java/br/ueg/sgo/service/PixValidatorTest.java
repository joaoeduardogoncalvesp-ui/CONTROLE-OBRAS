package br.ueg.sgo.service;

import br.ueg.sgo.exception.RegraNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Testes unitários do normalizador/validador de chave PIX (D09).
 */
@DisplayName("PixValidator (unitário)")
class PixValidatorTest {

    private static final String CPF = "52998224725";
    private static final String CNPJ = "11222333000181";
    private static final String UUID = "123e4567-e89b-42d3-a456-426614174000";

    @Nested
    @DisplayName("normalização do tipo")
    class Normalizacao {

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({
                "cpf, CPF",
                "CPF, CPF",
                "Cnpj, CNPJ",
                "e-mail, EMAIL",
                "E_MAIL, EMAIL",
                "telefone, TELEFONE",
                "celular, TELEFONE",
                "phone, TELEFONE",
                "aleatoria, ALEATORIA",
                "aleatória, ALEATORIA",
                "evp, ALEATORIA",
                "random, ALEATORIA"
        })
        void normaliza(String entrada, String esperado) {
            assertThat(PixValidator.normalizarTipo(entrada)).isEqualTo(esperado);
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   "})
        @DisplayName("tipo vazio vira nulo")
        void tipoVazio(String tipo) {
            assertThat(PixValidator.normalizarTipo(tipo)).isNull();
        }

        @ParameterizedTest(name = "recusa {0}")
        @ValueSource(strings = {"BITCOIN", "cartao", "123"})
        void tipoInvalido(String tipo) {
            assertThatThrownBy(() -> PixValidator.normalizarTipo(tipo))
                    .isInstanceOf(RegraNegocioException.class)
                    .hasMessageContaining("tipo de chave PIX inválido");
        }
    }

    @Nested
    @DisplayName("validação da chave")
    class Validacao {

        @ParameterizedTest(name = "aceita {0} como {1}")
        @CsvSource({
                "CPF, 52998224725",
                "CPF, 529.982.247-25",
                "CNPJ, 11222333000181",
                "CNPJ, 11.222.333/0001-81",
                "EMAIL, contato@empresa.com.br",
                "TELEFONE, (62) 99999-0000",
                "TELEFONE, 62999990000",
                "TELEFONE, 5562999990000",
                "ALEATORIA, 123e4567-e89b-42d3-a456-426614174000"
        })
        void chaveValida(String tipo, String chave) {
            assertThatCode(() -> PixValidator.validar(tipo, chave)).doesNotThrowAnyException();
        }

        @ParameterizedTest(name = "recusa {1} como {0}")
        @CsvSource({
                "CPF, 52998224724",
                "CNPJ, 11222333000182",
                "EMAIL, sem-arroba.com",
                "EMAIL, a@b",
                "TELEFONE, 1234",
                "ALEATORIA, nao-e-uuid"
        })
        void chaveInvalidaParaTipo(String tipo, String chave) {
            assertThatThrownBy(() -> PixValidator.validar(tipo, chave))
                    .isInstanceOf(RegraNegocioException.class)
                    .hasMessageContaining("chave PIX inválida");
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"  "})
        @DisplayName("chave vazia é aceita (PIX opcional)")
        void chaveVazia(String chave) {
            assertThatCode(() -> PixValidator.validar("CPF", chave)).doesNotThrowAnyException();
        }

        @ParameterizedTest(name = "infere o tipo de {0}")
        @ValueSource(strings = {
                "52998224725",
                "11222333000181",
                "contato@empresa.com",
                "123e4567-e89b-42d3-a456-426614174000",
                "62999990000"
        })
        void semTipoInformadoTentaInferir(String chave) {
            assertThatCode(() -> PixValidator.validar(null, chave)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("chave que não corresponde a nenhum tipo é recusada")
        void chaveNaoIdentificada() {
            assertThatThrownBy(() -> PixValidator.validar(null, "xyz"))
                    .isInstanceOf(RegraNegocioException.class)
                    .hasMessageContaining("não foi possível identificar o tipo da chave PIX");
        }

        @Test
        @DisplayName("chave aleatória com versão UUID inválida é recusada")
        void uuidVersaoInvalida() {
            assertThatThrownBy(() ->
                    PixValidator.validar("ALEATORIA", "123e4567-e89b-02d3-a456-426614174000"))
                    .isInstanceOf(RegraNegocioException.class);
        }
    }
}
