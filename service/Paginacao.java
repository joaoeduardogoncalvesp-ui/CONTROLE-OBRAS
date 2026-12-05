package br.ueg.sgo.service;

import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

/**
 * Paginação simples e reutilizável. As listas continuam sendo devolvidas como
 * array para preservar compatibilidade, e o total/página seguem em cabeçalhos
 * HTTP consumidos pela interface.
 */
public final class Paginacao {

    public static final int TAMANHO_PADRAO = 20;
    public static final int TAMANHO_MAXIMO = 100;

    private Paginacao() {
    }

    public static <T> Pagina<T> paginar(List<T> itens, Integer pagina, Integer tamanho) {
        int p = pagina == null || pagina < 0 ? 0 : pagina;
        int t = tamanho == null || tamanho <= 0 ? TAMANHO_PADRAO : Math.min(tamanho, TAMANHO_MAXIMO);
        long total = itens.size();
        int inicio = Math.min(p * t, itens.size());
        int fim = Math.min(inicio + t, itens.size());
        return new Pagina<>(itens.subList(inicio, fim), total, p, t);
    }

    public static <T> List<T> fatiar(List<T> itens, Integer pagina, Integer tamanho) {
        return paginar(itens, pagina, tamanho).itens();
    }

    public static void cabecalhos(HttpServletResponse response, Pagina<?> pagina) {
        response.setHeader("X-Total-Count", String.valueOf(pagina.total()));
        response.setHeader("X-Page", String.valueOf(pagina.pagina()));
        response.setHeader("X-Page-Size", String.valueOf(pagina.tamanho()));
        long paginas = pagina.total() == 0 ? 0 : (pagina.total() + pagina.tamanho() - 1) / pagina.tamanho();
        response.setHeader("X-Total-Pages", String.valueOf(paginas));
    }
}
