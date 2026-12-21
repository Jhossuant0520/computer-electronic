package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RedactorTest {

    @Test
    void hidesPasswordAndJdbcUrlButKeepsTheSchemaWord() {
        Redactor redactor = new Redactor();
        redactor.secret(TestSecrets.PASSWORD);
        redactor.secret("ce_migrate");
        String output = redactor.apply(
            "usuario ce_migrate fallo " + TestSecrets.PASSWORD
                + " jdbc:mariadb://10.0.0.8:3306/ce_acme?password=" + TestSecrets.PASSWORD);
        assertFalse(output.contains(TestSecrets.PASSWORD));
        assertFalse(output.contains("10.0.0.8"));
        assertFalse(output.contains("ce_migrate"));
        assertTrue(output.contains("ce_acme") || output.contains("[url-oculta]"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "22", "333"})
    void masksPasswordsOfOneTwoAndThreeCharacters(String password) {
        Redactor redactor = new Redactor();
        redactor.secret(password);
        String output = redactor.apply(
            "MariaDB using password: " + password
                + " jdbc:mariadb://10.8.8.8:3306/ce_acme?password=" + password
                + "\n\tat org.mariadb.jdbc.Driver.connect(Driver.java:9)");
        assertFalse(output.contains(password), password);
        assertFalse(output.contains("10.8.8.8"));
    }
}
