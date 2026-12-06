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
@Table(name = "topicos")
public class Topico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "autor_id", nullable = false)
    private Usuario autor;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(nullable = false, length = 10000)
    private String mensagem;

    @Column(name = "total_respostas", nullable = false)
    private int totalRespostas;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "editado_em")
    private Instant editadoEm;

    @Column(name = "ultima_atividade", nullable = false)
    private Instant ultimaAtividade;

    protected Topico() {
    }

    public Topico(Categoria categoria, Usuario autor, String titulo, String mensagem) {
        this.categoria = categoria;
        this.autor = autor;
        this.titulo = titulo;
        this.mensagem = mensagem;
        this.criadoEm = Instant.now();
        this.ultimaAtividade = this.criadoEm;
    }

    public void editar(String titulo, String mensagem) {
        this.titulo = titulo;
        this.mensagem = mensagem;
        this.editadoEm = Instant.now();
    }

    public void respostaAdicionada(Instant quando) {
        this.totalRespostas++;
        this.ultimaAtividade = quando;
    }

    public void respostaRemovida() {
        if (this.totalRespostas > 0) {
            this.totalRespostas--;
        }
    }

    public Long getId() { return id; }
    public Categoria getCategoria() { return categoria; }
    public Usuario getAutor() { return autor; }
    public String getTitulo() { return titulo; }
    public String getMensagem() { return mensagem; }
    public int getTotalRespostas() { return totalRespostas; }
    public Instant getCriadoEm() { return criadoEm; }
    public Instant getEditadoEm() { return editadoEm; }
    public Instant getUltimaAtividade() { return ultimaAtividade; }
}
