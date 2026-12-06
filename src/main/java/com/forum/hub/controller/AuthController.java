package com.forum.hub.controller;

import com.forum.hub.config.AppProperties;
import com.forum.hub.dto.AuthDTO;
import com.forum.hub.dto.UsuarioDTO;
import com.forum.hub.model.Usuario;
import com.forum.hub.security.ClientIp;
import com.forum.hub.security.CurrentUser;
import com.forum.hub.security.JwtUtil;
import com.forum.hub.security.LoginThrottle;
import com.forum.hub.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Map;

/**
 * Duas formas de entrar:
 * - POST /auth/login  → para clientes de API (Insomnia/Postman): devolve o token JWT no corpo;
 * - POST /auth/sessao → para o site: guarda o token num cookie HttpOnly, que o JavaScript não consegue ler
 *   (assim, mesmo um eventual XSS não roubaria o token).
 */
@RestController
public class AuthController {

    private final UsuarioService usuarios;
    private final JwtUtil jwt;
    private final LoginThrottle throttle;
    private final CurrentUser currentUser;
    private final AppProperties props;

    public AuthController(UsuarioService usuarios, JwtUtil jwt, LoginThrottle throttle,
                          CurrentUser currentUser, AppProperties props) {
        this.usuarios = usuarios;
        this.jwt = jwt;
        this.throttle = throttle;
        this.currentUser = currentUser;
        this.props = props;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    /** Só serve para o navegador receber o cookie do token CSRF. */
    @GetMapping("/auth/csrf")
    public ResponseEntity<Void> csrf() {
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/auth/me")
    public AuthDTO.Sessao me() {
        return new AuthDTO.Sessao(currentUser.find().map(UsuarioDTO.Perfil::de).orElse(null));
    }

    @PostMapping("/auth/login")
    public AuthDTO.Token login(@RequestBody AuthDTO.Login dados, HttpServletRequest request) {
        Usuario usuario = autenticar(dados, request);
        return new AuthDTO.Token(jwt.gerarToken(usuario), "Bearer", jwt.getValidade().toSeconds(),
                UsuarioDTO.Perfil.de(usuario));
    }

    @PostMapping("/auth/sessao")
    public ResponseEntity<AuthDTO.Sessao> sessao(@RequestBody AuthDTO.Login dados, HttpServletRequest request) {
        Usuario usuario = autenticar(dados, request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(jwt.gerarToken(usuario), jwt.getValidade()).toString())
                .body(new AuthDTO.Sessao(UsuarioDTO.Perfil.de(usuario)));
    }

    /** Sair: invalida os tokens do usuário em todos os aparelhos e apaga o cookie. */
    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout() {
        currentUser.find().ifPresent(u -> usuarios.encerrarSessoes(u.getId()));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
                .build();
    }

    private Usuario autenticar(AuthDTO.Login dados, HttpServletRequest request) {
        String email = dados == null ? null : dados.email();
        String ip = ClientIp.of(request);
        throttle.verificar(email, ip);
        try {
            Usuario usuario = usuarios.autenticar(email, dados == null ? null : dados.senha());
            throttle.sucesso(email, ip);
            return usuario;
        } catch (RuntimeException e) {
            throttle.falhou(email, ip);
            throw e;
        }
    }

    private ResponseCookie cookie(String valor, Duration validade) {
        return ResponseCookie.from(props.tokenCookie(), valor)
                .httpOnly(true)
                .secure(props.secureCookies())
                .sameSite("Strict")
                .path("/")
                .maxAge(validade)
                .build();
    }
}
