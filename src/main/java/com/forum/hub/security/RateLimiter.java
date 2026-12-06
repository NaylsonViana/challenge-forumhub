package com.forum.hub.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limitador de requisições por janela fixa, em memória.
 * Funciona para uma instância do servidor (o caso do plano gratuito do Render).
 */
@Component
public class RateLimiter {

    /** Teto de chaves guardadas, para que um atacante não esgote a memória criando chaves novas. */
    private static final int MAX_KEYS = 200_000;

    private record Window(long start, long length, AtomicInteger count) {
        boolean expired(long now) {
            return now - start >= length;
        }
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    /** Conta uma tentativa e diz se ela ainda está dentro do limite. */
    public boolean tryAcquire(String key, int limit, Duration window) {
        return hit(key, window) <= limit;
    }

    /** Conta uma ocorrência (ex.: senha errada) e devolve o total na janela atual. */
    public int hit(String key, Duration window) {
        long now = System.currentTimeMillis();
        if (windows.size() > MAX_KEYS) {
            cleanup();
        }
        Window w = windows.compute(key, (k, old) ->
                old == null || old.expired(now) ? new Window(now, window.toMillis(), new AtomicInteger()) : old);
        return w.count().incrementAndGet();
    }

    /** Consulta o total sem contar uma nova ocorrência. */
    public int peek(String key) {
        Window w = windows.get(key);
        if (w == null || w.expired(System.currentTimeMillis())) {
            return 0;
        }
        return w.count().get();
    }

    public void reset(String key) {
        windows.remove(key);
    }

    @Scheduled(fixedDelay = 60_000)
    public void cleanup() {
        long now = System.currentTimeMillis();
        windows.entrySet().removeIf(e -> e.getValue().expired(now));
        if (windows.size() > MAX_KEYS) {
            windows.clear();
        }
    }
}
