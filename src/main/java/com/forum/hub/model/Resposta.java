package com.forum.hub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "respostas")
public class Resposta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "topico_id", nullable = false)
    private Topico topico;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "autor_id", nullable = false)
    private Usuario autor;

    @Column(nullable = false, length = 10000)
    private String mensagem;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "editado_em")
    private Instant editadoEm;

    protected Resposta() {
    }

    public Resposta(Topico topico, Usuario autor, String mensagem) {
        this.topico = topico;
        this.autor = autor;
        this.mensagem = mensagem;
        this.criadoEm = Instant.now();
    }

    public void editar(String mensagem) {
        this.mensagem = mensagem;
        this.editadoEm = Instant.now();
    }

    public Long getId() { return id; }
    public Topico getTopico() { return topico; }
    public Usuario getAutor() { return autor; }
    public String getMensagem() { return mensagem; }
    public Instant getCriadoEm() { return criadoEm; }
    public Instant getEditadoEm() { return editadoEm; }
}
