package com.forum.hub.security;

import com.forum.hub.config.AppProperties;
import com.forum.hub.model.Usuario;
import com.forum.hub.repository.UsuarioRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Lê o token JWT de UM destes lugares:
 * - cabeçalho "Authorization: Bearer ..." (clientes de API, como Insomnia/Postman);
 * - cookie HttpOnly (o site). Se o cabeçalho existir, o cookie é ignorado.
 * Depois confere no BANCO se o usuário existe, não está banido e se o token não foi revogado.
 * Não é um @Component, para não ser registrado duas vezes (ele entra só na cadeia do Spring Security).
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwt;
    private final UsuarioRepository usuarios;
    private final String nomeCookie;

    public JwtAuthFilter(JwtUtil jwt, UsuarioRepository usuarios, AppProperties props) {
        this.jwt = jwt;
        this.usuarios = usuarios;
        this.nomeCookie = props.tokenCookie();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = extrairToken(request);
        if (token != null) {
            jwt.validar(token)
                    .flatMap(dados -> usuarios.findById(dados.usuarioId())
                            .filter(u -> !u.isBanido() && u.getTokenVersao() == dados.versao()))
                    .ifPresent(this::autenticar);
        }
        chain.doFilter(request, response);
    }

    private String extrairToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null) {
            return header.regionMatches(true, 0, "Bearer ", 0, 7) ? header.substring(7).trim() : null;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie c : cookies) {
            if (nomeCookie.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    private void autenticar(Usuario usuario) {
        var auth = new UsernamePasswordAuthenticationToken(usuario, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name())));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
    }
}
