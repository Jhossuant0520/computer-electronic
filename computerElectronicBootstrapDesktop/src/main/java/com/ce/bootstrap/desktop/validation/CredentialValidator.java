package com.ce.bootstrap.desktop.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.ce.bootstrap.desktop.security.CharArraySupport;

/**
 * Reglas locales alineadas con {@code BootstrapAdminService.validateBootstrapPassword}:
 * mínimo 8, mayúscula A-Z, minúscula a-z, dígito y carácter no alfanumérico.
 * La contraseña se recorre como {@code char[]} y no se convierte a {@code String}.
 */
public final class CredentialValidator {

    public static final int USERNAME_MIN = 3;
    public static final int USERNAME_MAX = 50;
    public static final int PASSWORD_MIN = 8;

    private static final Pattern EMAIL = Pattern.compile(
        "^[A-Za-z0-9_!#$%&'*+/=?`{|}~^.-]+@[A-Za-z0-9.-]+$");

    private CredentialValidator() {
    }

    public record Rule(String id, String label, boolean passed) {
    }

    public record Outcome(List<Rule> rules, List<String> errors) {
        public boolean valid() {
            return errors.isEmpty();
        }
    }

    public static Outcome evaluate(String username, String email, char[] password, char[] confirm, boolean owned) {
        List<Rule> rules = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        String user = username == null ? "" : username.trim();
        boolean userOk = user.length() >= USERNAME_MIN && user.length() <= USERNAME_MAX;
        rules.add(new Rule("username", "Usuario de 3 a 50 caracteres", userOk));
        if (!userOk) {
            errors.add("El nombre de usuario debe tener entre 3 y 50 caracteres.");
        }

        String mail = email == null ? "" : email.trim();
        boolean emailOk = EMAIL.matcher(mail).matches();
        rules.add(new Rule("email", "Correo con formato válido", emailOk));
        if (!emailOk) {
            errors.add("El formato del correo no es válido.");
        }

        PasswordFlags flags = inspect(password);
        rules.add(new Rule("len", "Mínimo 8 caracteres", flags.length));
        rules.add(new Rule("upper", "Al menos una mayúscula", flags.upper));
        rules.add(new Rule("lower", "Al menos una minúscula", flags.lower));
        rules.add(new Rule("digit", "Al menos un número", flags.digit));
        rules.add(new Rule("special", "Al menos un carácter especial", flags.special));
        if (!flags.accepted()) {
            errors.add("La contraseña no cumple la política del asistente.");
        }

        boolean match = flags.length && CharArraySupport.contentEquals(password, confirm);
        rules.add(new Rule("match", "Las contraseñas coinciden", match));
        if (!match) {
            errors.add("La confirmación de contraseña no coincide.");
        }

        rules.add(new Rule("owned", "Propiedad del correo confirmada", owned));
        if (!owned) {
            errors.add("Debes confirmar que controlas el correo.");
        }

        return new Outcome(List.copyOf(rules), List.copyOf(errors));
    }

    /**
     * Misma clasificación que las expresiones del backend, sin materializar la contraseña.
     */
    static PasswordFlags inspect(char[] password) {
        if (password == null || password.length == 0) {
            return PasswordFlags.EMPTY;
        }
        boolean upper = false;
        boolean lower = false;
        boolean digit = false;
        boolean special = false;
        for (char value : password) {
            if (value >= 'A' && value <= 'Z') {
                upper = true;
            } else if (value >= 'a' && value <= 'z') {
                lower = true;
            } else if (value >= '0' && value <= '9') {
                digit = true;
            } else {
                special = true;
            }
        }
        return new PasswordFlags(password.length >= PASSWORD_MIN, upper, lower, digit, special);
    }

    record PasswordFlags(boolean length, boolean upper, boolean lower, boolean digit, boolean special) {
        static final PasswordFlags EMPTY = new PasswordFlags(false, false, false, false, false);

        boolean accepted() {
            return length && upper && lower && digit && special;
        }
    }
}
