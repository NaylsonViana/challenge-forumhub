package com.forum.hub.service;

import com.forum.hub.dto.RespostaDTO;
import com.forum.hub.infra.ApiException;
import com.forum.hub.model.Resposta;
import com.forum.hub.model.Topico;
import com.forum.hub.model.Usuario;
import com.forum.hub.repository.RespostaRepository;
import com.forum.hub.repository.TopicoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class RespostaService {

    private final RespostaRepository repository;
    private final TopicoRepository topicos;

    public RespostaService(RespostaRepository repository, TopicoRepository topicos) {
        this.repository = repository;
        this.topicos = topicos;
    }

    @Transactional
    public RespostaDTO.Criada criar(Usuario autor, long topicoId, RespostaDTO.Nova dados) {
        String mensagem = TextRules.mensagem(dados.mensagem());
        Topico t = topicos.findById(topicoId).orElseThrow(() -> ApiException.notFound("Tópico não encontrado."));
        Resposta r = repository.save(new Resposta(t, autor, mensagem));
        t.respostaAdicionada(Instant.now());
        int ultimaPagina = Math.max(0, (t.getTotalRespostas() - 1) / TopicoService.TAMANHO_PAGINA);
        return new RespostaDTO.Criada(r.getId(), ultimaPagina);
    }

    @Transactional
    public void editar(Usuario quem, long id, RespostaDTO.Nova dados) {
        Resposta r = repository.detalhada(id).orElseThrow(() -> ApiException.notFound("Resposta não encontrada."));
        TopicoService.exigirAutorOuAdmin(quem, r.getAutor());
        r.editar(TextRules.mensagem(dados.mensagem()));
    }

    @Transactional
    public void deletar(Usuario quem, long id) {
        Resposta r = repository.detalhada(id).orElseThrow(() -> ApiException.notFound("Resposta não encontrada."));
        TopicoService.exigirAutorOuAdmin(quem, r.getAutor());
        r.getTopico().respostaRemovida();
        repository.delete(r);
    }
}
