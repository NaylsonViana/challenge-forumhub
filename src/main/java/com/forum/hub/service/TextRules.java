package com.forum.hub.service;

import com.forum.hub.infra.ApiException;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Regras de validação e limpeza de texto. Todo texto é tratado como TEXTO PURO:
 * nada é interpretado como HTML, nem no servidor nem no navegador.
 */
public final class TextRules {

    public static final int TITLE_MIN = 5;
    public static final int TITLE_MAX = 150;
    public static final int CONTENT_MAX = 10_000;
    public static final int PASSWORD_MIN = 10;
    public static final int PASSWORD_MAX = 64;

    private static final Pattern NOME = Pattern.compile("^[A-Za-z0-9_]{3,20}$");
    private static final Pattern EMAIL = Pattern.compile(
            "^[^\\s@]{1,64}@[A-Za-z0-9](?:[A-Za-z0-9-]{0,62}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,62}[A-Za-z0-9])?)+$");
    private static final Pattern MANY_BLANK_LINES = Pattern.compile("\n{3,}");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private static final Set<String> RESERVED_NAMES = Set.of(
            "admin", "administrador", "administrator", "adm", "root", "system", "sistema", "suporte",
            "support", "staff", "equipe", "moderador", "moderator", "mod", "forum", "null", "undefined",
            "anonimo", "anonymous", "oficial", "official", "security", "seguranca");

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "1234567890", "12345678910", "123456789a", "1234567890a", "0123456789", "9876543210",
            "1111111111", "0000000000", "aaaaaaaaaa", "qwertyuiop", "qwerty1234", "asdfghjkl1",
            "1q2w3e4r5t", "q1w2e3r4t5", "1qaz2wsx3edc", "abcdefghij", "abc1234567", "123456789abc",
            "password12", "password123", "password1234", "passw0rd123", "iloveyou123", "senha12345",
            "senha123456", "senhasenha", "minhasenha", "senhaforte", "mudar12345", "trocar123",
            "admin12345", "administrador", "brasil1234", "flamengo123", "corinthians", "palmeiras1",
            "saopaulo123", "vasco12345", "gremio1234", "naruto1234", "pokemon123", "dragonball1",
            "123mudar123", "teste12345", "teste123456", "welcome123", "princess123", "football123");

    private TextRules() {
    }

    /** Normaliza o texto e remove caracteres de controle e caracteres de inversão de direção (bidi). */
    public static String clean(String input) {
        if (input == null) {
            return "";
        }
        String text = Normalizer.normalize(input, Normalizer.Form.NFC)
                .replace("\r\n", "\n")
                .replace('\r', '\n');
        StringBuilder out = new StringBuilder(text.length());
        text.codePoints().forEach(cp -> {
            boolean allowedControl = cp == '\n' || cp == '\t';
            boolean control = Character.getType(cp) == Character.CONTROL;
            boolean bidi = (cp >= 0x202A && cp <= 0x202E) || (cp >= 0x2066 && cp <= 0x2069);
            boolean invisible = cp == 0xFEFF || cp == 0x200B;
            if (allowedControl || !(control || bidi || invisible)) {
                out.appendCodePoint(cp);
            }
        });
        return MANY_BLANK_LINES.matcher(out).replaceAll("\n\n").strip();
    }

    public static String cleanLine(String input) {
        return WHITESPACE.matcher(clean(input)).replaceAll(" ");
    }

    public static String titulo(String input) {
        String t = cleanLine(input);
        if (t.length() < TITLE_MIN || t.length() > TITLE_MAX) {
            throw ApiException.badRequest("O título precisa ter entre " + TITLE_MIN + " e " + TITLE_MAX + " caracteres.");
        }
        return t;
    }

    public static String mensagem(String input) {
        String c = clean(input);
        if (c.isEmpty() || c.length() > CONTENT_MAX) {
            throw ApiException.badRequest("A mensagem precisa ter entre 1 e " + CONTENT_MAX + " caracteres.");
        }
        return c;
    }

    /** Nome público de usuário: 3 a 20 caracteres, letras, números ou _. */
    public static String nome(String input) {
        String u = input == null ? "" : input.trim();
        if (!NOME.matcher(u).matches()) {
            throw ApiException.badRequest("O nome de usuário deve ter de 3 a 20 caracteres: letras, números ou _.");
        }
        String key = u.toLowerCase(Locale.ROOT);
        if (RESERVED_NAMES.contains(key) || key.startsWith("admin")) {
            throw ApiException.badRequest("Esse nome de usuário é reservado. Escolha outro.");
        }
        return u;
    }

    /** E-mail normalizado (minúsculas, sem espaços). Serve só para login: nunca é exibido. */
    public static String email(String input) {
        String e = input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
        if (e.length() > 254 || !EMAIL.matcher(e).matches()) {
            throw ApiException.badRequest("Informe um e-mail válido.");
        }
        return e;
    }

    public static void senha(String senha, String nome, String email) {
        if (senha == null || senha.length() < PASSWORD_MIN || senha.length() > PASSWORD_MAX) {
            throw ApiException.badRequest("A senha precisa ter entre " + PASSWORD_MIN + " e " + PASSWORD_MAX + " caracteres.");
        }
        // O BCrypt só considera os primeiros 72 bytes da senha.
        if (senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("A senha é longa demais.");
        }
        String lower = senha.toLowerCase(Locale.ROOT);
        if (nome != null && !nome.isEmpty() && lower.contains(nome.toLowerCase(Locale.ROOT))) {
            throw ApiException.badRequest("A senha não pode conter o nome de usuário.");
        }
        String local = email == null ? "" : email.substring(0, Math.max(0, email.indexOf('@')));
        if (local.length() >= 3 && lower.contains(local)) {
            throw ApiException.badRequest("A senha não pode conter o seu e-mail.");
        }
        if (COMMON_PASSWORDS.contains(lower) || senha.chars().distinct().count() < 4) {
            throw ApiException.badRequest("Essa senha é fácil demais de adivinhar. Escolha outra.");
        }
    }

    /** Transforma o texto digitado na busca em um padrão LIKE seguro (curingas escapados com !). */
    public static String likePattern(String query) {
        String q = cleanLine(query).toLowerCase(Locale.ROOT);
        if (q.length() < 2 || q.length() > 100) {
            throw ApiException.badRequest("A busca precisa ter entre 2 e 100 caracteres.");
        }
        String escaped = q.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }

    /** Gera o identificador de URL de uma categoria: "Dúvidas Gerais" vira "duvidas-gerais". */
    public static String slug(String name) {
        String s = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (s.length() > 40) {
            s = s.substring(0, 40).replaceAll("-+$", "");
        }
        if (s.isEmpty()) {
            throw ApiException.badRequest("O nome da categoria precisa ter letras ou números.");
        }
        return s;
    }
}
