package com.forum.hub.security;

import com.forum.hub.config.AppProperties;
import com.forum.hub.model.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * Cria e valida tokens JWT assinados com HMAC-SHA256.
 * A chave vem da variável JWT_SECRET (nunca do código) e o token carrega só o ID do usuário
 * e a "versão" da sessão — nada de e-mail ou outros dados pessoais.
 */
@Component
public class JwtUtil {

    private static final String EMISSOR = "forumhub";
    private static final int TAMANHO_MAXIMO = 2048;

    private final SecretKey chave;
    private final Duration validade;

    public JwtUtil(AppProperties props) {
        this.chave = Keys.hmacShaKeyFor(props.jwtSecret().getBytes(StandardCharsets.UTF_8));
        this.validade = props.jwtValidade();
    }

    public record Dados(long usuarioId, int versao) {
    }

    public String gerarToken(Usuario usuario) {
        Instant agora = Instant.now();
        return Jwts.builder()
                .issuer(EMISSOR)
                .subject(String.valueOf(usuario.getId()))
                .claim("ver", String.valueOf(usuario.getTokenVersao()))
                .issuedAt(Date.from(agora))
                .expiration(Date.from(agora.plus(validade)))
                .signWith(chave, Jwts.SIG.HS256)
                .compact();
    }

    public Duration getValidade() {
        return validade;
    }

    /** Devolve vazio para qualquer token inválido: assinatura errada, expirado, sem assinatura ("alg: none") etc. */
    public Optional<Dados> validar(String token) {
        if (token == null || token.isEmpty() || token.length() > TAMANHO_MAXIMO) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(chave)
                    .requireIssuer(EMISSOR)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            long id = Long.parseLong(claims.getSubject());
            int versao = Integer.parseInt(claims.get("ver", String.class));
            return Optional.of(new Dados(id, versao));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
