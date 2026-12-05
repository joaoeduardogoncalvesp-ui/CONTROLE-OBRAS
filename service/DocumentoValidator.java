package br.ueg.sgo.service;

public final class DocumentoValidator {

    private DocumentoValidator() {
    }

    public static boolean cpfValido(String cpf) {
        if (cpf == null) {
            return false;
        }
        String numero = cpf.replaceAll("\\D", "");
        if (numero.length() != 11 || numero.chars().distinct().count() == 1) {
            return false;
        }
        try {
            int d1 = digito(numero, 9, 10);
            int d2 = digito(numero, 10, 11);
            return numero.charAt(9) - '0' == d1 && numero.charAt(10) - '0' == d2;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static boolean cnpjValido(String cnpj) {
        if (cnpj == null) {
            return false;
        }
        String numero = cnpj.replaceAll("\\D", "");
        if (numero.length() != 14 || numero.chars().distinct().count() == 1) {
            return false;
        }
        try {
            int d1 = digitoCnpj(numero, 12, new int[]{5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
            int d2 = digitoCnpj(numero, 13, new int[]{6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
            return numero.charAt(12) - '0' == d1 && numero.charAt(13) - '0' == d2;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static int digito(String numero, int ate, int pesoInicial) {
        int soma = 0;
        for (int i = 0; i < ate; i++) {
            soma += (numero.charAt(i) - '0') * (pesoInicial - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    private static int digitoCnpj(String numero, int ate, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < ate; i++) {
            soma += (numero.charAt(i) - '0') * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }
}
