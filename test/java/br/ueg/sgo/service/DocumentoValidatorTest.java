package br.ueg.sgo.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes unitários do validador de CPF e CNPJ: puro Java, sem Spring e sem banco.
 */
@DisplayName("DocumentoValidator (unitário)")
class DocumentoValidatorTest {

    @Nested
    @DisplayName("CPF")
    class Cpf {

        @ParameterizedTest(name = "aceita {0}")
        @ValueSource(strings = {
                "52998224725",
                "529.982.247-25",
                "11144477735"
        })
        void cpfValido(String cpf) {
            assertThat(DocumentoValidator.cpfValido(cpf)).isTrue();
        }

        @ParameterizedTest(name = "recusa {0}")
        @ValueSource(strings = {
                "52998224724",
                "12345678900",
                "5299822472",
                "529982247251",
                "abcdefghijk"
        })
        void cpfInvalido(String cpf) {
            assertThat(DocumentoValidator.cpfValido(cpf)).isFalse();
        }

        @ParameterizedTest(name = "recusa repetidos {0}")
        @ValueSource(strings = {"00000000000", "11111111111", "99999999999"})
        void cpfComTodosOsDigitosIguais(String cpf) {
            assertThat(DocumentoValidator.cpfValido(cpf)).isFalse();
        }

        @Test
        @DisplayName("recusa nulo")
        void cpfNulo() {
            assertThat(DocumentoValidator.cpfValido(null)).isFalse();
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   "})
        @DisplayName("recusa vazio e em branco")
        void cpfVazio(String cpf) {
            assertThat(DocumentoValidator.cpfValido(cpf)).isFalse();
        }
    }

    @Nested
    @DisplayName("CNPJ")
    class Cnpj {

        @ParameterizedTest(name = "aceita {0}")
        @ValueSource(strings = {
                "11222333000181",
                "11.222.333/0001-81",
                "45723174000110"
        })
        void cnpjValido(String cnpj) {
            assertThat(DocumentoValidator.cnpjValido(cnpj)).isTrue();
        }

        @ParameterizedTest(name = "recusa {0}")
        @ValueSource(strings = {
                "11222333000182",
                "112223330001",
                "112223330001811",
                "abcdefghijklmn"
        })
        void cnpjInvalido(String cnpj) {
            assertThat(DocumentoValidator.cnpjValido(cnpj)).isFalse();
        }

        @ParameterizedTest(name = "recusa repetidos {0}")
        @CsvSource({"00000000000000", "11111111111111", "99999999999999"})
        void cnpjComTodosOsDigitosIguais(String cnpj) {
            assertThat(DocumentoValidator.cnpjValido(cnpj)).isFalse();
        }

        @Test
        @DisplayName("recusa nulo")
        void cnpjNulo() {
            assertThat(DocumentoValidator.cnpjValido(null)).isFalse();
        }
    }
}
