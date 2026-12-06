package com.forum.hub.controller;

import com.forum.hub.dto.UsuarioDTO;
import com.forum.hub.infra.ApiException;
import com.forum.hub.security.ClientIp;
import com.forum.hub.security.RateLimiter;
import com.forum.hub.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * Cadastro público. A listagem de usuários fica só na moderação (/admin/usuarios), sem e-mails nem senhas.
 * As antigas rotas DELETE /usuarios/{id} e /usuarios/corrigir-senhas foram removidas: deixavam
 * qualquer pessoa apagar contas ou mexer nas senhas de todos.
 */
@RestController
@RequestMapping("/usuarios")
public class UsuarioController {

    private final UsuarioService service;
    private final RateLimiter limiter;

    public UsuarioController(UsuarioService service, RateLimiter limiter) {
        this.service = service;
        this.limiter = limiter;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioDTO.Perfil criar(@RequestBody UsuarioDTO.Cadastro dados, HttpServletRequest request) {
        String ip = ClientIp.of(request);
        // Até 20 tentativas por hora (inclui erros de digitação) e até 5 contas criadas por hora, por IP.
        if (!limiter.tryAcquire("cadastro-tentativa:" + ip, 20, Duration.ofHours(1))
                || limiter.peek("cadastro-ok:" + ip) >= 5) {
            throw ApiException.tooManyRequests();
        }
        UsuarioDTO.Perfil criado = service.cadastrar(dados);
        limiter.hit("cadastro-ok:" + ip, Duration.ofHours(1));
        return criado;
    }
}
