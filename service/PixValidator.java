package br.ueg.sgo.service;

import br.ueg.sgo.exception.RegraNegocioException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validação das chaves PIX conforme o tipo informado no cadastro (D09).
 * Tipos aceitos: CPF, CNPJ, E-MAIL, TELEFONE e ALEATÓRIA (EVP).
 */
public final class PixValidator {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern UUID = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$");

    private PixValidator() {
    }

    public static String normalizarTipo(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return null;
        }
        String valor = tipo.trim().toUpperCase(Locale.ROOT)
                .replace("Á", "A")
                .replace("É", "E")
                .replace("Í", "I")
                .replace("Ó", "O")
                .replace("Ú", "U")
                .replace(" ", "_")
                .replace("-", "_");
        return switch (valor) {
            case "CPF" -> "CPF";
            case "CNPJ" -> "CNPJ";
            case "EMAIL", "E_MAIL" -> "EMAIL";
            case "TELEFONE", "PHONE", "CELULAR" -> "TELEFONE";
            case "ALEATORIA", "ALEATÓRIA", "EVP", "CHAVE_ALEATORIA", "RANDOM" -> "ALEATORIA";
            default -> throw new RegraNegocioException("tipo de chave PIX inválido");
        };
    }

    public static void validar(String tipo, String chave) {
        if (chave == null || chave.isBlank()) {
            return;
        }
        String tipoNormalizado = normalizarTipo(tipo);
        if (tipoNormalizado == null) {
            tipoNormalizado = inferirTipo(chave);
        }
        boolean valida = switch (tipoNormalizado) {
            case "CPF" -> DocumentoValidator.cpfValido(chave);
            case "CNPJ" -> DocumentoValidator.cnpjValido(chave);
            case "EMAIL" -> EMAIL.matcher(chave.trim()).matches();
            case "TELEFONE" -> telefoneValido(chave);
            case "ALEATORIA" -> UUID.matcher(chave.trim()).matches();
            default -> false;
        };
        if (!valida) {
            throw new RegraNegocioException("chave PIX inválida para o tipo " + tipoNormalizado);
        }
    }

    private static String inferirTipo(String chave) {
        String valor = chave.trim();
        if (EMAIL.matcher(valor).matches()) {
            return "EMAIL";
        }
        if (UUID.matcher(valor).matches()) {
            return "ALEATORIA";
        }
        String digitos = valor.replaceAll("\\D", "");
        if (digitos.length() == 11 && DocumentoValidator.cpfValido(digitos)) {
            return "CPF";
        }
        if (digitos.length() == 14 && DocumentoValidator.cnpjValido(digitos)) {
            return "CNPJ";
        }
        if (telefoneValido(valor)) {
            return "TELEFONE";
        }
        throw new RegraNegocioException("não foi possível identificar o tipo da chave PIX");
    }

    private static boolean telefoneValido(String chave) {
        String digitos = chave.replaceAll("\\D", "");
        if (digitos.length() == 13 && digitos.startsWith("55")) {
            digitos = digitos.substring(2);
        } else if (digitos.length() == 12 && digitos.startsWith("55")) {
            digitos = digitos.substring(2);
        }
        return digitos.length() == 10 || digitos.length() == 11;
    }
}
