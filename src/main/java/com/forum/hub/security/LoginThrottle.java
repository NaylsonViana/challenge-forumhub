package com.forum.hub.security;

import com.forum.hub.infra.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

/**
 * Proteção contra força bruta no login:
 * - até 5 senhas erradas por (e-mail + IP) a cada 15 minutos;
 * - até 30 tentativas por IP a cada 15 minutos;
 * - até 50 senhas erradas por e-mail (de qualquer IP) por hora, contra ataques distribuídos.
 * O bloqueio por (e-mail + IP) evita que um atacante consiga trancar a conta de outra pessoa.
 */
@Component
public class LoginThrottle {

    private static final Duration CURTO = Duration.ofMinutes(15);
    private static final Duration LONGO = Duration.ofHours(1);

    private final RateLimiter limiter;

    public LoginThrottle(RateLimiter limiter) {
        this.limiter = limiter;
    }

    /** Chamado ANTES de conferir a senha. */
    public void verificar(String email, String ip) {
        String chave = chave(email);
        boolean bloqueado = !limiter.tryAcquire("login-ip:" + ip, 30, CURTO)
                || limiter.peek(par(chave, ip)) >= 5
                || limiter.peek("login-falha-email:" + chave) >= 50;
        if (bloqueado) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas de login. Aguarde 15 minutos.");
        }
    }

    public void falhou(String email, String ip) {
        String chave = chave(email);
        limiter.hit(par(chave, ip), CURTO);
        limiter.hit("login-falha-email:" + chave, LONGO);
    }

    public void sucesso(String email, String ip) {
        limiter.reset(par(chave(email), ip));
    }

    private static String chave(String email) {
        String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return e.length() > 254 ? e.substring(0, 254) : e;
    }

    private static String par(String email, String ip) {
        return "login-falha:" + email + "|" + ip;
    }
}
