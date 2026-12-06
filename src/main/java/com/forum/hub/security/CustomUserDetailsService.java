package com.forum.hub.security;

import com.forum.hub.model.Usuario;
import com.forum.hub.repository.UsuarioRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Usado pelo AuthenticationManager no login. A mensagem de erro é sempre genérica:
 * quem tenta entrar nunca descobre se um e-mail está ou não cadastrado.
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;

    public CustomUserDetailsService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        String chave = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (chave.isEmpty() || chave.length() > 254) {
            throw new UsernameNotFoundException("not found");
        }
        Usuario usuario = usuarioRepository.findByEmail(chave)
                .orElseThrow(() -> new UsernameNotFoundException("not found"));
        return User.builder()
                .username(usuario.getEmail())
                .password(usuario.getSenhaHash())
                .roles(usuario.getPerfil().name())
                .accountLocked(usuario.isBanido())
                .build();
    }
}
