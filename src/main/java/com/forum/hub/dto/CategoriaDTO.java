package com.forum.hub.dto;

import com.forum.hub.model.Categoria;

public final class CategoriaDTO {

    private CategoriaDTO() {
    }

    public record Nova(String nome, String descricao) {
    }

    public record Detalhe(long id, String slug, String nome, String descricao, long totalTopicos) {
        public static Detalhe de(Categoria c, long totalTopicos) {
            return new Detalhe(c.getId(), c.getSlug(), c.getNome(), c.getDescricao(), totalTopicos);
        }
    }

    public record Ref(long id, String slug, String nome) {
        public static Ref de(Categoria c) {
            return new Ref(c.getId(), c.getSlug(), c.getNome());
        }
    }
}
