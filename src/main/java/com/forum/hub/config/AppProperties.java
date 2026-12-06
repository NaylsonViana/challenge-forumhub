package com.forum.hub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Configurações do app (prefixo "app" no application.yml). Falha ao subir se algum segredo estiver fraco. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String proxySecret,
        boolean requireProxySecret,
        boolean secureCookies,
        String jwtSecret,
        Duration jwtValidade,
        String tokenCookie,
        String adminNome,
        String adminEmail,
        String adminSenha) {

    /** Tamanho mínimo dos segredos (32 bytes = 256 bits, o exigido pelo HMAC-SHA256). */
    public static final int MIN_SECRET_LENGTH = 32;

    public AppProperties {
        proxySecret = proxySecret == null ? "" : proxySecret.trim();
        jwtSecret = jwtSecret == null ? "" : jwtSecret.trim();
        jwtValidade = jwtValidade == null ? Duration.ofHours(8) : jwtValidade;
        tokenCookie = tokenCookie == null || tokenCookie.isBlank() ? "__Host-forumhub_token" : tokenCookie.trim();
        adminNome = adminNome == null ? "" : adminNome.trim();
        adminEmail = adminEmail == null ? "" : adminEmail.trim();
        adminSenha = adminSenha == null ? "" : adminSenha;

        // Falha fechada: sem segredos fortes, o servidor nem sobe.
        if (requireProxySecret && proxySecret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                    "PROXY_SECRET ausente ou curto demais (mínimo " + MIN_SECRET_LENGTH + " caracteres).");
        }
        if (jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                    "JWT_SECRET ausente ou curto demais (mínimo " + MIN_SECRET_LENGTH + " caracteres).");
        }
        if (jwtValidade.isNegative() || jwtValidade.isZero() || jwtValidade.toDays() > 30) {
            throw new IllegalStateException("app.jwt-validade precisa estar entre 1 segundo e 30 dias.");
        }
    }

    public boolean proxySecretEnabled() {
        return !proxySecret.isEmpty();
    }
}
