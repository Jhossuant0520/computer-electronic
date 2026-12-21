package com.ce.dbmigrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;

class FlywayMigrationServiceTest {

    @Test
    void usesTheSameFlagsAsTheMavenProfileWithoutOpeningAConnection() {
        FluentConfiguration configuration = FlywayMigrationService.baseConfiguration("ce_acme");
        assertEquals(1, configuration.getLocations().length);
        assertTrue(configuration.getLocations()[0].toString().contains("db/flyway"));
        assertEquals(StandardCharsets.UTF_8, configuration.getEncoding());
        assertFalse(configuration.isBaselineOnMigrate());
        assertTrue(configuration.isValidateOnMigrate());
        assertTrue(configuration.isCleanDisabled());
        assertFalse(configuration.isCleanOnValidationError());
        assertFalse(configuration.isOutOfOrder());
        assertFalse(configuration.isCreateSchemas());
        assertTrue(configuration.isFailOnMissingLocations());
        assertTrue(configuration.isValidateMigrationNaming());
        assertEquals(0, configuration.getConnectRetries());
        assertEquals("ce_acme", configuration.getDefaultSchema());
        assertEquals("console", configuration.getLoggers()[0]);
        assertTrue(configuration.isPlaceholderReplacement());
    }

    @Test
    void doesNotExposeDisabledCommands() {
        Set<String> disabled = Set.of("clean", "repair", "baseline", "undo");
        for (Method method : FlywayMigrationService.class.getDeclaredMethods()) {
            assertFalse(disabled.contains(method.getName()), method.getName());
        }
    }
}
