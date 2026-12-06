package com.forum.hub.dto;

import com.forum.hub.model.Usuario;

import java.time.Instant;

/**
 * As entidades NUNCA são devolvidas direto pela API: assim o hash da senha e o e-mail jamais saem
 * do servidor, e o cliente não consegue alterar campos como "perfil" ou "banido".
 */
public final class UsuarioDTO {

    private UsuarioDTO() {
    }

    public record Cadastro(String nome, String email, String senha) {
    }

    public record Perfil(long id, String nome, String perfil) {
        public static Perfil de(Usuario u) {
            return new Perfil(u.getId(), u.getNome(), u.getPerfil().name());
        }
    }

    /** Autor de um post, como aparece para todos. */
    public record Autor(String nome, boolean admin) {
        public static Autor de(Usuario u) {
            return new Autor(u.getNome(), u.isAdmin());
        }
    }

    /** Linha da lista de moderação (sem e-mail: o admin não precisa dele para moderar). */
    public record Admin(long id, String nome, String perfil, boolean banido, String criadoEm) {
        public static Admin de(Usuario u) {
            return new Admin(u.getId(), u.getNome(), u.getPerfil().name(), u.isBanido(), iso(u.getCriadoEm()));
        }
    }

    /** O autor pode mexer no que escreveu; administradores podem mexer em tudo. */
    public static boolean podeModificar(Usuario quem, Usuario autor) {
        return quem != null && (quem.isAdmin() || quem.getId().equals(autor.getId()));
    }

    static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}
