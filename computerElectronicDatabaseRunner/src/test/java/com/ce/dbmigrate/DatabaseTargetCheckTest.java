package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class DatabaseTargetCheckTest {

    @Test
    void readsSelectDatabaseAndRejectsADifferentSchema() {
        AtomicReference<String> sql = new AtomicReference<>();
        DatabaseTargetCheck check = new DatabaseTargetCheck(
            (url, user, password) -> FakeJdbc.database("ce_acme", sql::set));
        check.assertCurrentDatabase(
            "jdbc:mariadb://127.0.0.1:1/ce_acme",
            "ce_migrate",
            TestSecrets.PASSWORD,
            "ce_acme");
        assertEquals("SELECT DATABASE()", sql.get());

        DatabaseTargetCheck mismatch = new DatabaseTargetCheck(
            (url, user, password) -> FakeJdbc.database("otra_base", ignored -> { }));
        RunnerFailure failure = assertThrows(
            RunnerFailure.class,
            () -> mismatch.assertCurrentDatabase("jdbc:mariadb://127.0.0.1:1/ce_acme", "ce", "secret", "ce_acme"));
        assertEquals(ExitCode.CONFIG, failure.exitCode());
        assertTrue(failure.getMessage().contains("otra_base"));
    }

    @Test
    void connectionErrorsDoNotEchoThePassword() {
        DatabaseTargetCheck check = new DatabaseTargetCheck((url, user, password) -> {
            throw new SQLException("Access denied " + password + " " + url, "28000", 1045);
        });
        RunnerFailure failure = assertThrows(
            RunnerFailure.class,
            () -> check.assertCurrentDatabase(
                "jdbc:mariadb://127.0.0.1:1/ce_acme",
                "ce_migrate",
                TestSecrets.PASSWORD,
                "ce_acme"));
        assertEquals(ExitCode.CONNECTION, failure.exitCode());
        assertTrue(failure.getCause().getMessage().contains(TestSecrets.PASSWORD));
        assertTrue(!failure.getMessage().contains(TestSecrets.PASSWORD));
    }
}
