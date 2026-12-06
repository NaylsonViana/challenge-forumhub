package com.forum.hub.security;

import jakarta.servlet.http.HttpServletRequest;

import java.util.regex.Pattern;

/**
 * Descobre o IP do visitante. O cabeçalho X-Client-IP só é aceito quando a requisição
 * veio do proxy da Vercel (que provou conhecer o segredo); caso contrário, usamos o IP da conexão.
 */
public final class ClientIp {

    public static final String ATTRIBUTE = ClientIp.class.getName();

    private static final Pattern IP = Pattern.compile("^[0-9A-Fa-f.:]{2,45}$");

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        Object fromProxy = request.getAttribute(ATTRIBUTE);
        if (fromProxy instanceof String ip) {
            return ip;
        }
        return request.getRemoteAddr();
    }

    public static boolean looksValid(String value) {
        return value != null && IP.matcher(value).matches();
    }
}
