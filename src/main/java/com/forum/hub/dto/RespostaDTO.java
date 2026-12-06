package com.forum.hub.dto;

import com.forum.hub.model.Resposta;
import com.forum.hub.model.Usuario;

import static com.forum.hub.dto.UsuarioDTO.iso;

public final class RespostaDTO {

    private RespostaDTO() {
    }

    public record Nova(String mensagem) {
    }

    /** "pagina" indica em qual página do tópico a nova resposta aparece. */
    public record Criada(long id, int pagina) {
    }

    public record Detalhe(long id, String mensagem, UsuarioDTO.Autor autor, String criadoEm,
                          String editadoEm, boolean podeEditar) {
        public static Detalhe de(Resposta r, Usuario quem) {
            return new Detalhe(r.getId(), r.getMensagem(), UsuarioDTO.Autor.de(r.getAutor()),
                    iso(r.getCriadoEm()), iso(r.getEditadoEm()), UsuarioDTO.podeModificar(quem, r.getAutor()));
        }
    }
}
