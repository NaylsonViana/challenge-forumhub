package com.forum.hub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Locale;

/**
 * Conta de usuário. O nome é público; o e-mail serve só para login e NUNCA é devolvido pela API.
 * A senha é guardada apenas como hash BCrypt.
 */
@Entity
@Table(name = "usuarios")
public class Usuario {

    public enum Perfil { USUARIO, ADMIN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String nome;

    /** Nome em minúsculas, para garantir que "Ana" e "ana" não coexistam. */
    @Column(name = "nome_chave", nullable = false, length = 20, unique = true)
    private String nomeChave;

    @Column(nullable = false, length = 254, unique = true)
    private String email;

    @Column(name = "senha_hash", nullable = false, length = 100)
    private String senhaHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Perfil perfil;

    @Column(nullable = false)
    private boolean banido;

    /** Muda a cada logout ou banimento: tokens JWT antigos param de valer na hora. */
    @Column(name = "token_versao", nullable = false)
    private int tokenVersao;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    protected Usuario() {
    }

    public Usuario(String nome, String email, String senhaHash, Perfil perfil) {
        this.nome = nome;
        this.nomeChave = chaveDoNome(nome);
        this.email = email;
        this.senhaHash = senhaHash;
        this.perfil = perfil;
        this.criadoEm = Instant.now();
    }

    public static String chaveDoNome(String nome) {
        return nome.toLowerCase(Locale.ROOT);
    }

    /** Invalida todos os tokens já emitidos para este usuário. */
    public void encerrarSessoes() {
        this.tokenVersao++;
    }

    public void setBanido(boolean banido) {
        this.banido = banido;
        if (banido) {
            encerrarSessoes();
        }
    }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getEmail() { return email; }
    public String getSenhaHash() { return senhaHash; }
    public Perfil getPerfil() { return perfil; }
    public boolean isBanido() { return banido; }
    public int getTokenVersao() { return tokenVersao; }
    public Instant getCriadoEm() { return criadoEm; }
    public boolean isAdmin() { return perfil == Perfil.ADMIN; }
}
