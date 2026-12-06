package com.forum.hub.controller;

import com.forum.hub.dto.PaginaDTO;
import com.forum.hub.dto.RespostaDTO;
import com.forum.hub.dto.TopicoDTO;
import com.forum.hub.infra.ApiException;
import com.forum.hub.model.Usuario;
import com.forum.hub.security.ClientIp;
import com.forum.hub.security.CurrentUser;
import com.forum.hub.security.RateLimiter;
import com.forum.hub.service.RespostaService;
import com.forum.hub.service.TopicoService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Duration;

@RestController
@RequestMapping("/topicos")
public class TopicoController {

    static final Duration MINUTO = Duration.ofMinutes(1);
    static final Duration DIA = Duration.ofDays(1);

    private final TopicoService service;
    private final RespostaService respostas;
    private final CurrentUser currentUser;
    private final RateLimiter limiter;

    public TopicoController(TopicoService service, RespostaService respostas, CurrentUser currentUser,
                            RateLimiter limiter) {
        this.service = service;
        this.respostas = respostas;
        this.currentUser = currentUser;
        this.limiter = limiter;
    }

    // ---------- Leitura (pública) ----------

    @GetMapping
    public PaginaDTO<TopicoDTO.Resumo> listar(@RequestParam(required = false) String categoria,
                                              @RequestParam(required = false) String busca,
                                              @RequestParam(defaultValue = "0") int pagina,
                                              HttpServletRequest request) {
        if (busca != null && !busca.isBlank()
                && !limiter.tryAcquire("busca:" + ClientIp.of(request), 30, MINUTO)) {
            throw ApiException.tooManyRequests();
        }
        if (categoria != null && categoria.length() > 40) {
            throw ApiException.notFound("Categoria não encontrada.");
        }
        return service.listar(categoria, busca, pagina);
    }

    @GetMapping("/{id}")
    public TopicoDTO.Detalhe detalhar(@PathVariable long id, @RequestParam(defaultValue = "0") int pagina) {
        return service.detalhar(id, pagina, currentUser.find().orElse(null));
    }

    // ---------- Escrita (exige login) ----------

    @PostMapping
    public ResponseEntity<TopicoDTO.Criado> criar(@RequestBody TopicoDTO.Novo dados) {
        Usuario usuario = currentUser.require();
        limitar(usuario, "topico", 3, MINUTO);
        limitar(usuario, "topico-dia", 30, DIA);
        long id = service.criar(usuario, dados);
        return ResponseEntity.created(URI.create("/topicos/" + id)).body(new TopicoDTO.Criado(id));
    }

    @PutMapping("/{id}")
    public void atualizar(@PathVariable long id, @RequestBody TopicoDTO.Edicao dados) {
        Usuario usuario = currentUser.require();
        limitar(usuario, "edicao", 20, MINUTO);
        service.editar(usuario, id, dados);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletar(@PathVariable long id) {
        Usuario usuario = currentUser.require();
        limitar(usuario, "exclusao", 20, MINUTO);
        service.apagar(usuario, id);
    }

    @PostMapping("/{id}/respostas")
    @ResponseStatus(HttpStatus.CREATED)
    public RespostaDTO.Criada responder(@PathVariable long id, @RequestBody RespostaDTO.Nova dados) {
        Usuario usuario = currentUser.require();
        limitar(usuario, "resposta", 10, MINUTO);
        limitar(usuario, "resposta-dia", 300, DIA);
        return respostas.criar(usuario, id, dados);
    }

    private void limitar(Usuario usuario, String acao, int maximo, Duration janela) {
        if (!limiter.tryAcquire(acao + ":" + usuario.getId(), maximo, janela)) {
            throw ApiException.tooManyRequests();
        }
    }
}
