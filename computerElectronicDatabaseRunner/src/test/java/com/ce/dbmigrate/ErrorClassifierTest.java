package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.sql.SQLException;

import org.flywaydb.core.api.ErrorCode;
import org.flywaydb.core.api.ErrorDetails;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.flywaydb.core.internal.exception.FlywaySqlException;
import org.junit.jupiter.api.Test;

class ErrorClassifierTest {

    @Test
    void mapsControlledAndFlywayFailures() {
        assertEquals(ExitCode.CONFIG, ErrorClassifier.classify(new RunnerFailure(ExitCode.CONFIG, "x"), "migrate"));
        assertEquals(
            ExitCode.VALIDATION,
            ErrorClassifier.classify(
                new FlywayValidateException(new ErrorDetails(new ErrorCode() { }, "checksum"), "pendiente"),
                "validate"));
        assertEquals(
            ExitCode.MIGRATION,
            ErrorClassifier.classify(new FlywayException("fallo al aplicar"), "migrate"));
        assertEquals(
            ExitCode.VALIDATION,
            ErrorClassifier.classify(new FlywayException("no se pudo validar"), "validate"));
        assertEquals(ExitCode.UNEXPECTED, ErrorClassifier.classify(new IllegalStateException("roto"), "migrate"));
    }

    @Test
    void mapsConnectionAndAuthenticationFailures() {
        SQLException denied = new SQLException("Access denied for user", "28000", 1045);
        assertEquals(ExitCode.CONNECTION, ErrorClassifier.classify(denied, "migrate"));
        assertEquals(
            ExitCode.CONNECTION,
            ErrorClassifier.classify(new FlywaySqlException("Database: jdbc:mariadb://localhost/ce", denied), "validate"));
        assertEquals(
            ExitCode.CONNECTION,
            ErrorClassifier.classify(new SQLException("unknown database", "42000", 1049), "migrate"));
        assertEquals(
            ExitCode.MIGRATION,
            ErrorClassifier.classify(
                new FlywayException("sql", new SQLException("syntax", "42000", 1064)),
                "migrate"));
    }

    @Test
    void publicMessageRedactsTheSentinel() {
        Redactor redactor = new Redactor();
        redactor.secret(TestSecrets.PASSWORD);
        String message = ErrorClassifier.publicMessage(
            new SQLException("Access denied " + TestSecrets.PASSWORD + " jdbc:mariadb://10.1.1.8:3306/ce_acme"),
            redactor,
            ExitCode.CONNECTION);
        assertFalse(message.contains(TestSecrets.PASSWORD));
        assertFalse(message.contains("10.1.1.8"));
        assertEquals(true, message.contains("exit=11"));
    }
}
