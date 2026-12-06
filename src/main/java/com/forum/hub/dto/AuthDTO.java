package com.forum.hub.dto;

/** Dados de entrada e saída da autenticação. */
public final class AuthDTO {

    private AuthDTO() {
    }

    public record Login(String email, String senha) {
    }

    /** Resposta do login via API (Insomnia/Postman): o token vai no corpo. */
    public record Token(String token, String tipo, long expiraEmSegundos, UsuarioDTO.Perfil usuario) {
    }

    /** Resposta de /auth/me e do login pelo site (o token fica num cookie HttpOnly, fora do alcance do JavaScript). */
    public record Sessao(UsuarioDTO.Perfil usuario) {
    }
}
