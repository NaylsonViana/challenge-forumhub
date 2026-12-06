package com.forum.hub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "categorias")
public class Categoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40, unique = true)
    private String slug;

    @Column(nullable = false, length = 60)
    private String nome;

    @Column(nullable = false, length = 200)
    private String descricao;

    @Column(nullable = false)
    private int ordem;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    protected Categoria() {
    }

    public Categoria(String slug, String nome, String descricao, int ordem) {
        this.slug = slug;
        this.nome = nome;
        this.descricao = descricao;
        this.ordem = ordem;
        this.criadoEm = Instant.now();
    }

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getNome() { return nome; }
    public String getDescricao() { return descricao; }
    public int getOrdem() { return ordem; }
}
