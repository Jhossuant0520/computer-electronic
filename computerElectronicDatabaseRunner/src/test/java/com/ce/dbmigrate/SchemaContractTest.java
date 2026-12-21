package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SchemaContractTest {

    @Test
    void acceptsLoopbackHostsAndDefaultPort() {
        assertDoesNotThrow(() -> SchemaContract.assertAligned(
            "jdbc:mariadb://localhost/ce_acme",
            "jdbc:mysql://127.0.0.1:3306/ce_acme?useUnicode=true&characterEncoding=utf8",
            "ce_acme"));
        assertDoesNotThrow(() -> SchemaContract.assertAligned(
            "jdbc:mariadb://[::1]:3306/ce_acme",
            "jdbc:mysql://localhost/ce_acme",
            " ce_acme "));
    }

    @Test
    void rejectsHostMismatch() {
        RunnerFailure failure = assertThrows(RunnerFailure.class, () -> SchemaContract.assertAligned(
            "jdbc:mariadb://db.interno:3306/ce_acme",
            "jdbc:mysql://localhost:3306/ce_acme",
            "ce_acme"));
        assertEquals(ExitCode.CONFIG, failure.exitCode());
        assertTrue(failure.getMessage().contains("host"));
    }

    @Test
    void rejectsPortMismatch() {
        RunnerFailure failure = assertThrows(RunnerFailure.class, () -> SchemaContract.assertAligned(
            "jdbc:mariadb://127.0.0.1:3307/ce_acme",
            "jdbc:mysql://localhost:3306/ce_acme",
            "ce_acme"));
        assertEquals(ExitCode.CONFIG, failure.exitCode());
        assertTrue(failure.getMessage().contains("3307"));
        assertTrue(failure.getMessage().contains("3306"));
    }

    @Test
    void rejectsSchemaMismatch() {
        RunnerFailure failure = assertThrows(RunnerFailure.class, () -> SchemaContract.assertAligned(
            "jdbc:mariadb://localhost:3306/ce_acme",
            "jdbc:mysql://localhost:3306/otra_base",
            "ce_acme"));
        assertEquals(ExitCode.CONFIG, failure.exitCode());
        assertTrue(failure.getMessage().contains("no describen la misma base"));
    }

    @Test
    void rejectsForbiddenAndSystemSchemas() {
        for (String schema : new String[] {
            "solarfishdb", "mysql", "information_schema", "performance_schema", "sys", "test"
        }) {
            RunnerFailure failure = assertThrows(RunnerFailure.class, () -> SchemaContract.assertAligned(
                "jdbc:mariadb://localhost:3306/" + schema,
                "jdbc:mysql://localhost:3306/" + schema,
                schema));
            assertEquals(ExitCode.CONFIG, failure.exitCode());
            assertTrue(failure.getMessage().contains("prohibido"), schema);
        }
    }

    @Test
    void rejectsInvalidNamesAndDoesNotInventADefault() {
        RunnerFailure blank = assertThrows(RunnerFailure.class, () -> SchemaContract.requireExpected("  "));
        assertTrue(blank.getMessage().contains("no aplica un schema por defecto"));

        RunnerFailure missing = assertThrows(RunnerFailure.class, () -> SchemaContract.requireExpected(null));
        assertTrue(missing.getMessage().contains("no aplica un schema por defecto"));

        assertThrows(RunnerFailure.class, () -> SchemaContract.requireName("CE_Acme"));
        assertThrows(RunnerFailure.class, () -> SchemaContract.requireName("1ce"));
        assertThrows(RunnerFailure.class, () -> SchemaContract.requireName("a".repeat(65)));
        assertDoesNotThrow(() -> SchemaContract.requireName("a" + "b".repeat(63)));
    }

    @Test
    void rejectsCredentialsFailoverAndMysqlFlywayUrl() {
        RunnerFailure mysql = assertThrows(RunnerFailure.class, () -> SchemaContract.assertAligned(
            "jdbc:mysql://localhost:3306/ce_acme",
            "jdbc:mysql://localhost:3306/ce_acme",
            "ce_acme"));
        assertTrue(mysql.getMessage().contains("jdbc:mariadb://"));

        RunnerFailure embedded = assertThrows(RunnerFailure.class, () -> JdbcEndpoint.parse(
            "jdbc:mariadb://ce_user:" + TestSecrets.PASSWORD + "@localhost:3306/ce_acme",
            JdbcEndpoint.Role.FLYWAY));
        assertTrue(!embedded.getMessage().contains(TestSecrets.PASSWORD));

        RunnerFailure query = assertThrows(RunnerFailure.class, () -> JdbcEndpoint.parse(
            "jdbc:mariadb://localhost:3306/ce_acme?user=ce_user&password=" + TestSecrets.PASSWORD,
            JdbcEndpoint.Role.FLYWAY));
        assertTrue(!query.getMessage().contains(TestSecrets.PASSWORD));

        assertThrows(RunnerFailure.class, () -> JdbcEndpoint.parse(
            "jdbc:mariadb:replication://localhost:3306/ce_acme",
            JdbcEndpoint.Role.FLYWAY));
        assertThrows(RunnerFailure.class, () -> JdbcEndpoint.parse(
            "jdbc:mariadb:failover://localhost:3306/ce_acme",
            JdbcEndpoint.Role.FLYWAY));
        assertThrows(RunnerFailure.class, () -> JdbcEndpoint.parse(
            "jdbc:mysql:replication://localhost:3306/ce_acme",
            JdbcEndpoint.Role.APPLICATION));
        assertThrows(RunnerFailure.class, () -> JdbcEndpoint.parse(
            "jdbc:mariadb://db1,db2:3306/ce_acme",
            JdbcEndpoint.Role.FLYWAY));
        assertThrows(RunnerFailure.class, () -> JdbcEndpoint.parse(
            "jdbc:mariadb://localhost:3306",
            JdbcEndpoint.Role.FLYWAY));
    }
}
