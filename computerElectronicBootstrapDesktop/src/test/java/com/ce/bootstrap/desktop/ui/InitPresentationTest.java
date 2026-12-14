package com.ce.bootstrap.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.ce.bootstrap.desktop.lock.BootstrapProcessLock;
import com.ce.bootstrap.desktop.process.BootstrapLaunchException;
import com.ce.bootstrap.desktop.process.BootstrapProcessLauncher;
import com.ce.bootstrap.desktop.process.ProcessExecutionResult;

class InitPresentationTest {

    @Test
    void mapsOperationalResultsWithoutSecrets() {
        InitPresentation.View created = InitPresentation.of(ProcessExecutionResult.of(0, "perfil=bootstrap"));
        assertEquals(InitPresentation.CREATED, created.title());
        assertTrue(created.message().contains("administrador fue creado"));

        InitPresentation.View skipped = InitPresentation.of(ProcessExecutionResult.of(2, "perfil=bootstrap"));
        assertEquals(InitPresentation.SKIPPED, skipped.title());

        InitPresentation.View failed = InitPresentation.of(ProcessExecutionResult.of(1, "perfil=bootstrap"));
        assertEquals(InitPresentation.FAILED, failed.title());
        assertFalse(failed.message().contains("stdout"));

        InitPresentation.View timeout = InitPresentation.of(
            ProcessExecutionResult.of(1, BootstrapProcessLauncher.TIMEOUT_NOTE));
        assertEquals(InitPresentation.TIMEOUT_MESSAGE, timeout.message());
    }

    @Test
    void exposesSafeLaunchErrors() {
        assertEquals(
            BootstrapProcessLock.BUSY_MESSAGE,
            InitPresentation.messageFor(new BootstrapLaunchException(BootstrapProcessLock.BUSY_MESSAGE)));
        assertEquals(
            BootstrapProcessLauncher.MISSING_JAR,
            InitPresentation.messageFor(new BootstrapLaunchException(BootstrapProcessLauncher.MISSING_JAR)));
        assertEquals(
            BootstrapProcessLauncher.MISSING_CONFIG,
            InitPresentation.messageFor(new BootstrapLaunchException(BootstrapProcessLauncher.MISSING_CONFIG)));
        assertEquals(
            InitPresentation.GENERIC_START_ERROR,
            InitPresentation.messageFor(new RuntimeException("stack with password=secret")));
    }
}
