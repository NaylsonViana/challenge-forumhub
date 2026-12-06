package com.forum.hub.controller;

import com.forum.hub.dto.CategoriaDTO;
import com.forum.hub.dto.PaginaDTO;
import com.forum.hub.dto.UsuarioDTO;
import com.forum.hub.model.Usuario;
import com.forum.hub.security.CurrentUser;
import com.forum.hub.service.CategoriaService;
import com.forum.hub.service.TopicoService;
import com.forum.hub.service.UsuarioService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rotas de moderação. Dupla checagem: o Spring Security exige o perfil ADMIN,
 * e cada rota confere de novo com o usuário recém-carregado do banco (requireAdmin).
 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final CurrentUser currentUser;
    private final UsuarioService usuarios;
    private final CategoriaService categorias;

    public AdminController(CurrentUser currentUser, UsuarioService usuarios, CategoriaService categorias) {
        this.currentUser = currentUser;
        this.usuarios = usuarios;
        this.categorias = categorias;
    }

    @GetMapping("/usuarios")
    public PaginaDTO<UsuarioDTO.Admin> usuarios(@RequestParam(defaultValue = "") String busca,
                                                @RequestParam(defaultValue = "0") int pagina) {
        currentUser.requireAdmin();
        return usuarios.listar(busca, TopicoService.limitarPagina(pagina));
    }

    @PostMapping("/usuarios/{id}/banir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void banir(@PathVariable long id) {
        Usuario admin = currentUser.requireAdmin();
        usuarios.definirBanimento(admin, id, true);
    }

    @PostMapping("/usuarios/{id}/desbanir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desbanir(@PathVariable long id) {
        Usuario admin = currentUser.requireAdmin();
        usuarios.definirBanimento(admin, id, false);
    }

    @PostMapping("/categorias")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoriaDTO.Detalhe criarCategoria(@RequestBody CategoriaDTO.Nova dados) {
        currentUser.requireAdmin();
        return categorias.criar(dados);
    }

    @DeleteMapping("/categorias/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void apagarCategoria(@PathVariable long id) {
        currentUser.requireAdmin();
        categorias.apagar(id);
    }
}
