package com.forum.hub.security;

import com.forum.hub.config.AppProperties;
import com.forum.hub.infra.JsonResponses;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

/**
 * Primeira barreira de toda requisição:
 * 1. exige o segredo do proxy (o backend não aceita acesso direto, só via Vercel);
 * 2. limita o tamanho do corpo da requisição;
 * 3. aplica um limite geral de requisições por IP.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EdgeFilter extends OncePerRequestFilter {

    public static final int MAX_BODY_BYTES = 64 * 1024;
    private static final String HEALTH_PATH = "/health";

    private final AppProperties props;
    private final RateLimiter limiter;
    private final byte[] secret;

    public EdgeFilter(AppProperties props, RateLimiter limiter) {
        this.props = props;
        this.limiter = limiter;
        this.secret = props.proxySecret().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        boolean health = HEALTH_PATH.equals(request.getRequestURI());

        if (props.proxySecretEnabled() && !health) {
            String received = request.getHeader("X-Proxy-Secret");
            // Comparação em tempo constante, para não vazar o segredo por medição de tempo.
            if (received == null || !MessageDigest.isEqual(received.getBytes(StandardCharsets.UTF_8), secret)) {
                JsonResponses.error(response, 403, "Acesso negado.");
                return;
            }
            String ip = request.getHeader("X-Client-IP");
            if (ClientIp.looksValid(ip)) {
                request.setAttribute(ClientIp.ATTRIBUTE, ip);
            }
        }

        if (!limiter.tryAcquire("global:" + ClientIp.of(request), 300, Duration.ofMinutes(1))) {
            response.setHeader("Retry-After", "60");
            JsonResponses.error(response, 429, "Muitas requisições. Aguarde um pouco e tente de novo.");
            return;
        }

        if (request.getContentLengthLong() > MAX_BODY_BYTES) {
            JsonResponses.error(response, 413, "Conteúdo grande demais.");
            return;
        }

        chain.doFilter(new LimitedBodyRequest(request), response);
    }

    /** Garante o limite de tamanho mesmo quando o cliente não informa Content-Length. */
    private static final class LimitedBodyRequest extends HttpServletRequestWrapper {

        LimitedBodyRequest(HttpServletRequest request) {
            super(request);
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            ServletInputStream in = super.getInputStream();
            return new ServletInputStream() {
                private long read;

                @Override
                public int read() throws IOException {
                    int b = in.read();
                    if (b != -1) {
                        count(1);
                    }
                    return b;
                }

                @Override
                public int read(byte[] buf, int off, int len) throws IOException {
                    int n = in.read(buf, off, len);
                    if (n > 0) {
                        count(n);
                    }
                    return n;
                }

                private void count(int n) throws IOException {
                    read += n;
                    if (read > MAX_BODY_BYTES) {
                        throw new IOException("Corpo da requisição acima do limite");
                    }
                }

                @Override
                public boolean isFinished() {
                    return in.isFinished();
                }

                @Override
                public boolean isReady() {
                    return in.isReady();
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    in.setReadListener(listener);
                }
            };
        }

        @Override
        public BufferedReader getReader() throws IOException {
            String enc = getCharacterEncoding();
            return new BufferedReader(new InputStreamReader(getInputStream(),
                    enc == null ? StandardCharsets.UTF_8.name() : enc));
        }
    }
}
