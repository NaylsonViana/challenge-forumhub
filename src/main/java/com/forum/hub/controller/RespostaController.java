package com.forum.hub.controller;

import com.forum.hub.dto.RespostaDTO;
import com.forum.hub.infra.ApiException;
import com.forum.hub.model.Usuario;
import com.forum.hub.security.CurrentUser;
import com.forum.hub.security.RateLimiter;
import com.forum.hub.service.RespostaService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Respostas são criadas em POST /topicos/{id}/respostas; aqui ficam edição e exclusão. */
@RestController
@RequestMapping("/respostas")
public class RespostaController {

    private final RespostaService service;
    private final CurrentUser currentUser;
    private final RateLimiter limiter;

    public RespostaController(RespostaService service, CurrentUser currentUser, RateLimiter limiter) {
        this.service = service;
        this.currentUser = currentUser;
        this.limiter = limiter;
    }

    @PutMapping("/{id}")
    public void atualizar(@PathVariable long id, @RequestBody RespostaDTO.Nova dados) {
        Usuario usuario = currentUser.require();
        limitar(usuario, "edicao");
        service.editar(usuario, id, dados);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletar(@PathVariable long id) {
        Usuario usuario = currentUser.require();
        limitar(usuario, "exclusao");
        service.deletar(usuario, id);
    }

    private void limitar(Usuario usuario, String acao) {
        if (!limiter.tryAcquire(acao + ":" + usuario.getId(), 20, TopicoController.MINUTO)) {
            throw ApiException.tooManyRequests();
        }
    }
}
