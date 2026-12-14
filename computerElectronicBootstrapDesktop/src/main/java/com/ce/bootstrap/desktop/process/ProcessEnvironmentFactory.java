package com.ce.bootstrap.desktop.process;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.ce.bootstrap.desktop.security.CharArraySupport;

/**
 * Arma el entorno del proceso hijo a partir de una lista blanca.
 * <p>
 * {@code ProcessBuilder.environment()} empieza como copia del padre. Esta clase
 * vacía esa copia y vuelve a escribir solo lo necesario. Así no viajan
 * {@code DB_PASSWORD}, {@code JWT_SECRET}, {@code MAIL_PASSWORD} ni el resto de
 * credenciales que el padre tuviera por accidente.
 * <p>
 * La base, el JWT y el correo salen del archivo indicado por {@code CE_CONFIG_FILE}.
 * La contraseña del administrador sí entra en el entorno, porque el backend la lee
 * de ahí, y se retira del mapa del padre al terminar. Retirarla no borra la copia
 * del sistema operativo ni la del proceso hijo.
 */
public final class ProcessEnvironmentFactory {

    public static final String PROFILE_KEY = "SPRING_PROFILES_ACTIVE";
    public static final String CONFIG_KEY = "CE_CONFIG_FILE";
    public static final String USERNAME_KEY = "BOOTSTRAP_ADMIN_USERNAME";
    public static final String EMAIL_KEY = "BOOTSTRAP_ADMIN_EMAIL";
    public static final String PASSWORD_KEY = "BOOTSTRAP_ADMIN_PASSWORD";
    public static final String OWNED_KEY = "BOOTSTRAP_ADMIN_EMAIL_OWNED";

    /**
     * Variables de Windows que Java necesita para arrancar. Se copian solo si el
     * padre ya las tiene. {@code PATH} no está: se reescribe aparte.
     */
    public static final List<String> COPIED_SYSTEM_KEYS = List.of(
        "SystemRoot",
        "WINDIR",
        "SystemDrive",
        "TEMP",
        "TMP",
        "USERPROFILE",
        "HOMEDRIVE",
        "HOMEPATH");

    /** Claves que el lanzador escribe a propósito, además del sistema. */
    public static final List<String> EXPLICIT_KEYS = List.of(
        PROFILE_KEY,
        CONFIG_KEY,
        USERNAME_KEY,
        EMAIL_KEY,
        PASSWORD_KEY,
        OWNED_KEY,
        "PATH");

    private static final List<String> SCRUBBED_KEYS = List.of(
        PASSWORD_KEY,
        USERNAME_KEY,
        EMAIL_KEY,
        OWNED_KEY);

    private ProcessEnvironmentFactory() {
    }

    public static void isolate(Map<String, String> environment, LaunchRequest request) {
        Objects.requireNonNull(environment, "environment");
        Objects.requireNonNull(request, "request");

        Map<String, String> kept = copySystem(environment);
        String systemRoot = kept.get("SystemRoot");
        environment.clear();
        if (systemRoot == null || systemRoot.isBlank()) {
            throw new BootstrapLaunchException("Falta SystemRoot para iniciar Java en Windows.");
        }
        environment.putAll(kept);
        environment.put("PATH", systemRoot + "\\System32");
        environment.put(PROFILE_KEY, BootstrapCommand.PROFILE);
        environment.put(CONFIG_KEY, request.localConfigFile().toAbsolutePath().toString());
        if (request.username() != null) {
            environment.put(USERNAME_KEY, request.username());
        }
        if (request.email() != null) {
            environment.put(EMAIL_KEY, request.email());
        }
        environment.put(OWNED_KEY, request.emailOwned() ? "yes" : "no");
        char[] password = request.password();
        if (password != null) {
            environment.put(PASSWORD_KEY, new String(password));
            CharArraySupport.clear(password);
        }
    }

    /**
     * Suelta las credenciales del mapa del padre. No alcanza a las copias que el
     * sistema ya entregó al hijo ni al texto que siga vivo hasta la recolección.
     */
    public static void scrub(Map<String, String> environment) {
        if (environment == null) {
            return;
        }
        for (String key : SCRUBBED_KEYS) {
            environment.remove(key);
        }
    }

    private static Map<String, String> copySystem(Map<String, String> environment) {
        Map<String, String> kept = new LinkedHashMap<>();
        String systemRoot = lookup(environment, "SystemRoot");
        if (systemRoot == null || systemRoot.isBlank()) {
            systemRoot = lookup(environment, "WINDIR");
        }
        if (systemRoot != null && !systemRoot.isBlank()) {
            kept.put("SystemRoot", systemRoot);
        }
        for (String key : COPIED_SYSTEM_KEYS) {
            if ("SystemRoot".equalsIgnoreCase(key)) {
                continue;
            }
            String value = lookup(environment, key);
            if (value != null && !value.isBlank()) {
                kept.put(key, value);
            }
        }
        return kept;
    }

    private static String lookup(Map<String, String> environment, String key) {
        String direct = environment.get(key);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, String> entry : environment.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public static boolean isExplicitOrSystem(String key) {
        if (key == null) {
            return false;
        }
        for (String allowed : COPIED_SYSTEM_KEYS) {
            if (allowed.equalsIgnoreCase(key)) {
                return true;
            }
        }
        for (String allowed : EXPLICIT_KEYS) {
            if (allowed.equalsIgnoreCase(key)) {
                return true;
            }
        }
        return false;
    }
}
