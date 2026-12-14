package com.ce.bootstrap.desktop.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.ce.bootstrap.desktop.security.CharArraySupport;

class CredentialValidatorTest {

    @Test
    void aceptaContrasenaCompleta() {
        assertTrue(evaluate("SecretPass1!", "SecretPass1!").valid());
    }

    @Test
    void rechazaSinMayuscula() {
        assertFalse(rule("secretpass1!", "upper"));
    }

    @Test
    void rechazaSinMinuscula() {
        assertFalse(rule("SECRETPASS1!", "lower"));
    }

    @Test
    void rechazaSinNumero() {
        assertFalse(rule("SecretPass!", "digit"));
    }

    @Test
    void rechazaSinEspecial() {
        assertFalse(rule("SecretPass1", "special"));
    }

    @Test
    void rechazaLongitudInsuficiente() {
        assertFalse(rule("Aa1!", "len"));
    }

    @Test
    void rechazaConfirmacionDistinta() {
        char[] password = "SecretPass1!".toCharArray();
        char[] confirm = "SecretPass1?".toCharArray();
        try {
            var outcome = CredentialValidator.evaluate("ceo", "ceo@ce.local", password, confirm, true);
            assertFalse(outcome.valid());
            assertFalse(passed(outcome, "match"));
            assertTrue(passed(outcome, "upper"));
        } finally {
            CharArraySupport.clear(password);
            CharArraySupport.clear(confirm);
        }
    }

    @Test
    void rechazaArreglosNulosOVacios() {
        var missing = CredentialValidator.evaluate("ceo", "ceo@ce.local", null, null, true);
        assertFalse(missing.valid());
        assertFalse(passed(missing, "len"));

        char[] empty = new char[0];
        var blank = CredentialValidator.evaluate("ceo", "ceo@ce.local", empty, empty, true);
        assertFalse(blank.valid());
        CharArraySupport.clear(empty);
    }

    private static CredentialValidator.Outcome evaluate(String password, String confirm) {
        char[] pass = password.toCharArray();
        char[] again = confirm.toCharArray();
        try {
            return CredentialValidator.evaluate("ceo", "ceo@ce.local", pass, again, true);
        } finally {
            CharArraySupport.clear(pass);
            CharArraySupport.clear(again);
        }
    }

    private static boolean rule(String password, String ruleId) {
        return passed(evaluate(password, password), ruleId);
    }

    private static boolean passed(CredentialValidator.Outcome outcome, String ruleId) {
        return outcome.rules().stream()
            .filter(rule -> rule.id().equals(ruleId))
            .findFirst()
            .orElseThrow()
            .passed();
    }
}
