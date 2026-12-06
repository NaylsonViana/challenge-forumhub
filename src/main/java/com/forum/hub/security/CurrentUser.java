package com.forum.hub.security;

import com.forum.hub.infra.ApiException;
import com.forum.hub.model.Usuario;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Usuário logado nesta requisição. Ele foi carregado do BANCO pelo JwtAuthFilter agora mesmo,
 * então banimentos e mudanças de perfil valem na hora, mesmo com um token ainda dentro da validade.
 */
@Component
public class CurrentUser {

    public Optional<Usuario> find() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Usuario usuario) {
            return Optional.of(usuario);
        }
        return Optional.empty();
    }

    public Usuario require() {
        return find().orElseThrow(ApiException::unauthorized);
    }

    public Usuario requireAdmin() {
        Usuario u = require();
        if (!u.isAdmin()) {
            throw ApiException.forbidden();
        }
        return u;
    }
}
