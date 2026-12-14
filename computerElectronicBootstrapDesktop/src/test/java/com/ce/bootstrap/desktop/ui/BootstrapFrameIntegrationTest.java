package com.ce.bootstrap.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.ce.bootstrap.desktop.config.LaunchTarget;
import com.ce.bootstrap.desktop.process.BootstrapLaunchController;
import com.ce.bootstrap.desktop.process.BootstrapProcessLauncher;
import com.ce.bootstrap.desktop.process.InitSubmission;
import com.ce.bootstrap.desktop.process.LaunchRequest;
import com.ce.bootstrap.desktop.process.ProcessExecutionResult;
import com.ce.bootstrap.desktop.security.CharArraySupport;

class BootstrapFrameIntegrationTest {

    private static final char[] SECRET = "SecretPass1!".toCharArray();

    @Test
    void productionFrameUsesTheRealController() throws Exception {
        AtomicReference<BootstrapFrame> frame = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> frame.set(new BootstrapFrame()));
        try {
            assertInstanceOf(BootstrapLaunchController.class, frame.get().submission());
            assertFalse(frame.get().initializeButton().isEnabled());
            assertEquals(InitPresentation.READY, frame.get().statusTitle());
        } finally {
            SwingUtilities.invokeAndWait(() -> frame.get().dispose());
        }
    }

    @Test
    void buttonEnablesOnlyWhenCredentialsAreValid(@TempDir Path dir) throws Exception {
        Harness harness = harness(dir);
        try {
            SwingUtilities.invokeAndWait(() -> assertFalse(harness.frame.initializeButton().isEnabled()));
            SwingUtilities.invokeAndWait(() -> harness.frame.fillForTest("admin", "admin@example.com", SECRET.clone(), true));
            SwingUtilities.invokeAndWait(() -> assertTrue(harness.frame.initializeButton().isEnabled()));
            SwingUtilities.invokeAndWait(() -> harness.frame.fillForTest("admin", "correo-invalido", SECRET.clone(), true));
            SwingUtilities.invokeAndWait(() -> assertFalse(harness.frame.initializeButton().isEnabled()));
        } finally {
            harness.close();
        }
    }

    @Test
    void initializationRunsOffTheEdt(@TempDir Path dir) throws Exception {
        Harness harness = harness(dir);
        harness.fake.hold = new CountDownLatch(1);
        try {
            SwingUtilities.invokeAndWait(() -> {
                harness.frame.fillForTest("admin", "admin@example.com", SECRET.clone(), true);
                harness.frame.startInitialization();
            });
            assertTrue(harness.fake.started.await(3, TimeUnit.SECONDS));
            assertFalse(harness.fake.thread.get().startsWith("AWT-EventQueue"));
            AtomicReference<Boolean> edtFree = new AtomicReference<>(false);
            SwingUtilities.invokeAndWait(() -> edtFree.set(true));
            assertTrue(edtFree.get());
            SwingUtilities.invokeAndWait(() -> assertFalse(harness.frame.initializeButton().isEnabled()));
            assertEquals(InitPresentation.RUNNING, harness.frame.statusTitle());
        } finally {
            harness.fake.hold.countDown();
            harness.close();
        }
    }

    @Test
    void createdSkippedFailedAndTimeoutUpdateThePanel(@TempDir Path dir) throws Exception {
        assertOutcome(dir, ProcessExecutionResult.of(0, quietNote()), InitPresentation.CREATED,
            "administrador fue creado");
        assertOutcome(dir, ProcessExecutionResult.of(2, quietNote()), InitPresentation.SKIPPED,
            "No se creó otro usuario");
        assertOutcome(dir, ProcessExecutionResult.of(1, quietNote()), InitPresentation.FAILED,
            "La inicialización no se completó.");
        assertOutcome(dir, ProcessExecutionResult.of(1, BootstrapProcessLauncher.TIMEOUT_NOTE),
            InitPresentation.FAILED, InitPresentation.TIMEOUT_MESSAGE);
    }

    @Test
    void aSecondStartIsIgnoredWhileTheFirstIsRunning(@TempDir Path dir) throws Exception {
        Harness harness = harness(dir);
        harness.fake.hold = new CountDownLatch(1);
        harness.fake.result = ProcessExecutionResult.of(2, quietNote());
        try {
            SwingUtilities.invokeAndWait(() -> {
                harness.frame.fillForTest("admin", "admin@example.com", SECRET.clone(), true);
                harness.frame.startInitialization();
                harness.frame.startInitialization();
            });
            assertEquals(1, harness.fake.calls.get());
            SwingUtilities.invokeAndWait(() -> assertFalse(harness.frame.initializeButton().isEnabled()));
        } finally {
            harness.fake.hold.countDown();
            harness.close();
        }
    }

    @Test
    void temporaryPasswordIsClearedAfterTheResult(@TempDir Path dir) throws Exception {
        Harness harness = harness(dir);
        harness.fake.result = ProcessExecutionResult.of(0, quietNote());
        try {
            SwingUtilities.invokeAndWait(() -> {
                harness.frame.fillForTest("admin", "admin@example.com", SECRET.clone(), true);
                harness.frame.startInitialization();
            });
            awaitTitle(harness.frame, InitPresentation.CREATED);
            assertTrue(cleared(harness.fake.last.get().password()));
            SwingUtilities.invokeAndWait(() -> assertTrue(harness.frame.secretsCleared()));
            assertFalse(harness.notice.get().contains("SecretPass1!"));
            SwingUtilities.invokeAndWait(() -> assertFalse(harness.frame.initializeButton().isEnabled()));
        } finally {
            harness.close();
        }
    }

    private static void assertOutcome(Path dir, ProcessExecutionResult result, String title, String message)
            throws Exception {
        Harness harness = harness(dir);
        harness.fake.result = result;
        try {
            SwingUtilities.invokeAndWait(() -> {
                harness.frame.fillForTest("admin", "admin@example.com", SECRET.clone(), true);
                harness.frame.startInitialization();
            });
            awaitTitle(harness.frame, title);
            assertTrue(harness.notice.get().contains(message));
            assertFalse(harness.notice.get().contains("SecretPass1!"));
            assertFalse(harness.notice.get().contains("stdout"));
        } finally {
            harness.close();
        }
    }

    private static void awaitTitle(BootstrapFrame frame, String title) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < deadline) {
            AtomicReference<String> current = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> current.set(frame.statusTitle()));
            if (title.equals(current.get())) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Estado no alcanzado: " + title);
    }

    private static boolean cleared(char[] value) {
        if (value == null || value.length == 0) {
            return false;
        }
        for (char ch : value) {
            if (ch != '\0') {
                return false;
            }
        }
        return true;
    }

    private static String quietNote() {
        return "perfil=bootstrap; truncado=false; stdoutLineas=0; stderrLineas=0; lectura=completa";
    }

    private static Harness harness(Path dir) throws Exception {
        Path jar = Files.createTempFile(dir, "backend", ".jar");
        Path config = Files.createTempFile(dir, "local", ".properties");
        Path java = Path.of(System.getProperty("java.home"), "bin", "java.exe");
        if (!Files.isRegularFile(java)) {
            java = Path.of(System.getProperty("java.home"), "bin", "java");
        }
        LaunchTarget target = new LaunchTarget(java, jar, config, dir, Duration.ofSeconds(5));
        FakeSubmission fake = new FakeSubmission();
        AtomicReference<String> notice = new AtomicReference<>("");
        AtomicReference<BootstrapFrame> frame = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> frame.set(new BootstrapFrame(
            fake,
            target,
            (owner, title, message) -> notice.set(title + "\n" + message))));
        return new Harness(frame.get(), fake, notice);
    }

    private record Harness(BootstrapFrame frame, FakeSubmission fake, AtomicReference<String> notice) {
        void close() throws Exception {
            if (fake.hold != null) {
                fake.hold.countDown();
            }
            SwingUtilities.invokeAndWait(frame::dispose);
        }
    }

    private static final class FakeSubmission implements InitSubmission {
        private final AtomicInteger calls = new AtomicInteger();
        private final AtomicReference<String> thread = new AtomicReference<>();
        private final AtomicReference<LaunchRequest> last = new AtomicReference<>();
        private final CountDownLatch started = new CountDownLatch(1);
        private volatile CountDownLatch hold;
        private volatile ProcessExecutionResult result = ProcessExecutionResult.of(0, quietNote());

        @Override
        public boolean isBusy() {
            return false;
        }

        @Override
        public CompletableFuture<ProcessExecutionResult> submit(LaunchRequest request) {
            calls.incrementAndGet();
            last.set(request);
            return CompletableFuture.supplyAsync(() -> {
                thread.set(Thread.currentThread().getName());
                started.countDown();
                if (hold != null) {
                    try {
                        hold.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
                CharArraySupport.clear(request.password());
                return result;
            });
        }

        @Override
        public void close() {
            if (hold != null) {
                hold.countDown();
            }
        }
    }
}
