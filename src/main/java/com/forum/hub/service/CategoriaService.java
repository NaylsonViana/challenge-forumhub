package com.forum.hub.service;

import com.forum.hub.dto.CategoriaDTO;
import com.forum.hub.infra.ApiException;
import com.forum.hub.model.Categoria;
import com.forum.hub.repository.CategoriaRepository;
import com.forum.hub.repository.TopicoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CategoriaService {

    private final CategoriaRepository repository;
    private final TopicoRepository topicos;

    public CategoriaService(CategoriaRepository repository, TopicoRepository topicos) {
        this.repository = repository;
        this.topicos = topicos;
    }

    @Transactional(readOnly = true)
    public List<CategoriaDTO.Detalhe> listar() {
        Map<Long, Long> totais = new HashMap<>();
        for (Object[] linha : topicos.totalPorCategoria()) {
            totais.put((Long) linha[0], (Long) linha[1]);
        }
        return repository.findAllByOrderByOrdemAscNomeAsc().stream()
                .map(c -> CategoriaDTO.Detalhe.de(c, totais.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional
    public CategoriaDTO.Detalhe criar(CategoriaDTO.Nova dados) {
        String nome = TextRules.cleanLine(dados.nome());
        String descricao = TextRules.cleanLine(dados.descricao());
        if (nome.length() < 2 || nome.length() > 60) {
            throw ApiException.badRequest("O nome da categoria precisa ter entre 2 e 60 caracteres.");
        }
        if (descricao.length() > 200) {
            throw ApiException.badRequest("A descrição pode ter no máximo 200 caracteres.");
        }
        String slug = TextRules.slug(nome);
        if (repository.existsBySlug(slug)) {
            throw ApiException.conflict("Já existe uma categoria com esse nome.");
        }
        Categoria salva = repository.save(new Categoria(slug, nome, descricao, repository.maiorOrdem() + 1));
        return CategoriaDTO.Detalhe.de(salva, 0);
    }

    @Transactional
    public void apagar(long id) {
        Categoria c = repository.findById(id).orElseThrow(() -> ApiException.notFound("Categoria não encontrada."));
        if (topicos.existsByCategoria(c)) {
            throw ApiException.conflict("A categoria ainda tem tópicos. Apague ou mova os tópicos antes.");
        }
        repository.delete(c);
    }
}
