package com.ce.dbmigrate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Quita credenciales y URL JDBC de cualquier texto que vaya a salir del proceso.
 * No hay longitud mínima: una contraseña de un carácter también se sustituye.
 */
public final class Redactor {

    private static final Pattern JDBC_URL = Pattern.compile("(?i)jdbc:[a-z0-9]+:[^\\s\\\"']+");
    private static final String MASK = "******";

    private final List<String> secrets = new ArrayList<>();

    public void secret(String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        remember(value);
        String trimmed = value.trim();
        if (!trimmed.isEmpty() && !trimmed.equals(value)) {
            remember(trimmed);
        }
    }

    private void remember(String token) {
        if (token.isEmpty() || MASK.equals(token) || secrets.contains(token)) {
            return;
        }
        secrets.add(token);
        String encoded = URLEncoder.encode(token, StandardCharsets.UTF_8);
        if (!encoded.isEmpty() && !encoded.equals(token) && !secrets.contains(encoded)) {
            secrets.add(encoded);
        }
    }

    public String apply(String text) {
        if (text == null || text.isEmpty()) {
            return text == null ? "" : text;
        }
        String result = text;
        List<String> ordered = new ArrayList<>(secrets);
        ordered.sort(Comparator.comparingInt(String::length).reversed());
        for (String secret : ordered) {
            result = result.replace(secret, MASK);
        }
        return JDBC_URL.matcher(result).replaceAll("[url-oculta]");
    }
}
