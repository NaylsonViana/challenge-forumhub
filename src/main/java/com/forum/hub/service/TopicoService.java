package com.forum.hub.service;

import com.forum.hub.dto.CategoriaDTO;
import com.forum.hub.dto.PaginaDTO;
import com.forum.hub.dto.RespostaDTO;
import com.forum.hub.dto.TopicoDTO;
import com.forum.hub.dto.UsuarioDTO;
import com.forum.hub.infra.ApiException;
import com.forum.hub.model.Categoria;
import com.forum.hub.model.Resposta;
import com.forum.hub.model.Topico;
import com.forum.hub.model.Usuario;
import com.forum.hub.repository.CategoriaRepository;
import com.forum.hub.repository.RespostaRepository;
import com.forum.hub.repository.TopicoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TopicoService {

    public static final int TAMANHO_PAGINA = 20;
    public static final int PAGINA_MAXIMA = 10_000;

    private final TopicoRepository repository;
    private final CategoriaRepository categorias;
    private final RespostaRepository respostas;

    public TopicoService(TopicoRepository repository, CategoriaRepository categorias, RespostaRepository respostas) {
        this.repository = repository;
        this.categorias = categorias;
        this.respostas = respostas;
    }

    public static int limitarPagina(int pagina) {
        return Math.max(0, Math.min(pagina, PAGINA_MAXIMA));
    }

    @Transactional(readOnly = true)
    public PaginaDTO<TopicoDTO.Resumo> listar(String slugCategoria, String busca, int pagina) {
        Pageable pageable = PageRequest.of(limitarPagina(pagina), TAMANHO_PAGINA,
                Sort.by(Sort.Direction.DESC, "ultimaAtividade").and(Sort.by(Sort.Direction.DESC, "id")));
        Categoria categoria = null;
        if (slugCategoria != null && !slugCategoria.isBlank()) {
            categoria = categorias.findBySlug(slugCategoria.trim())
                    .orElseThrow(() -> ApiException.notFound("Categoria não encontrada."));
        }
        Page<Topico> resultado;
        if (busca != null && !busca.isBlank()) {
            String padrao = TextRules.likePattern(busca);
            resultado = categoria == null
                    ? repository.buscar(padrao, pageable)
                    : repository.buscarNaCategoria(categoria, padrao, pageable);
        } else {
            resultado = categoria == null ? repository.recentes(pageable) : repository.daCategoria(categoria, pageable);
        }
        return PaginaDTO.de(resultado, TopicoDTO.Resumo::de);
    }

    @Transactional(readOnly = true)
    public TopicoDTO.Detalhe detalhar(long id, int pagina, Usuario quem) {
        Topico t = repository.detalhado(id).orElseThrow(() -> ApiException.notFound("Tópico não encontrado."));
        Page<Resposta> pagRespostas = respostas.doTopico(t, PageRequest.of(limitarPagina(pagina), TAMANHO_PAGINA));
        return new TopicoDTO.Detalhe(t.getId(), t.getTitulo(), t.getMensagem(), CategoriaDTO.Ref.de(t.getCategoria()),
                UsuarioDTO.Autor.de(t.getAutor()), t.getTotalRespostas(), iso(t.getCriadoEm()), iso(t.getEditadoEm()),
                UsuarioDTO.podeModificar(quem, t.getAutor()),
                PaginaDTO.de(pagRespostas, r -> RespostaDTO.Detalhe.de(r, quem)));
    }

    /** O autor é SEMPRE o usuário logado: o cliente não consegue publicar em nome de outra pessoa. */
    @Transactional
    public long criar(Usuario autor, TopicoDTO.Novo dados) {
        if (dados.categoriaId() == null) {
            throw ApiException.badRequest("Escolha uma categoria.");
        }
        Categoria c = categorias.findById(dados.categoriaId())
                .orElseThrow(() -> ApiException.badRequest("Categoria inválida."));
        String titulo = TextRules.titulo(dados.titulo());
        String mensagem = TextRules.mensagem(dados.mensagem());
        if (repository.existsByTituloAndMensagem(titulo, mensagem)) {
            throw ApiException.conflict("Já existe um tópico com esse título e essa mensagem.");
        }
        return repository.save(new Topico(c, autor, titulo, mensagem)).getId();
    }

    @Transactional
    public void editar(Usuario quem, long id, TopicoDTO.Edicao dados) {
        Topico t = repository.detalhado(id).orElseThrow(() -> ApiException.notFound("Tópico não encontrado."));
        exigirAutorOuAdmin(quem, t.getAutor());
        String titulo = TextRules.titulo(dados.titulo());
        String mensagem = TextRules.mensagem(dados.mensagem());
        if (repository.existeOutroIgual(titulo, mensagem, t.getId())) {
            throw ApiException.conflict("Já existe um tópico com esse título e essa mensagem.");
        }
        t.editar(titulo, mensagem);
    }

    @Transactional
    public void apagar(Usuario quem, long id) {
        Topico t = repository.detalhado(id).orElseThrow(() -> ApiException.notFound("Tópico não encontrado."));
        exigirAutorOuAdmin(quem, t.getAutor());
        respostas.apagarDoTopico(t);
        repository.delete(t);
    }

    /** Impede que alguém edite ou apague o conteúdo de outra pessoa trocando o ID na URL (IDOR). */
    static void exigirAutorOuAdmin(Usuario quem, Usuario autor) {
        if (!UsuarioDTO.podeModificar(quem, autor)) {
            throw ApiException.forbidden();
        }
    }

    private static String iso(java.time.Instant i) {
        return i == null ? null : i.toString();
    }
}
