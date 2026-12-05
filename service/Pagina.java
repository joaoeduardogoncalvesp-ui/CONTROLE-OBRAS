package br.ueg.sgo.service;

import java.util.List;

/** Resultado paginado usado pelas listas da API (RNF01). */
public record Pagina<T>(List<T> itens, long total, int pagina, int tamanho) {
}
