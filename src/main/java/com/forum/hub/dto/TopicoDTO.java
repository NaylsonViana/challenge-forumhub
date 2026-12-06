package com.forum.hub.dto;

import com.forum.hub.model.Topico;

import static com.forum.hub.dto.UsuarioDTO.iso;

public final class TopicoDTO {

    private TopicoDTO() {
    }

    public record Novo(Long categoriaId, String titulo, String mensagem) {
    }

    public record Edicao(String titulo, String mensagem) {
    }

    public record Criado(long id) {
    }

    public record Resumo(long id, String titulo, CategoriaDTO.Ref categoria, UsuarioDTO.Autor autor,
                         int totalRespostas, String criadoEm, String ultimaAtividade) {
        public static Resumo de(Topico t) {
            return new Resumo(t.getId(), t.getTitulo(), CategoriaDTO.Ref.de(t.getCategoria()),
                    UsuarioDTO.Autor.de(t.getAutor()), t.getTotalRespostas(),
                    iso(t.getCriadoEm()), iso(t.getUltimaAtividade()));
        }
    }

    public record Detalhe(long id, String titulo, String mensagem, CategoriaDTO.Ref categoria,
                          UsuarioDTO.Autor autor, int totalRespostas, String criadoEm, String editadoEm,
                          boolean podeEditar, PaginaDTO<RespostaDTO.Detalhe> respostas) {
    }
}
