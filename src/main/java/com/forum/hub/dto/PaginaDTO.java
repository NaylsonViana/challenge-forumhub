package com.forum.hub.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Página de resultados. "pagina" começa em 0. */
public record PaginaDTO<T>(List<T> itens, int pagina, int totalPaginas, long totalItens) {

    public static <E, T> PaginaDTO<T> de(Page<E> page, Function<E, T> mapper) {
        return new PaginaDTO<>(page.getContent().stream().map(mapper).toList(),
                page.getNumber(), page.getTotalPages(), page.getTotalElements());
    }
}
