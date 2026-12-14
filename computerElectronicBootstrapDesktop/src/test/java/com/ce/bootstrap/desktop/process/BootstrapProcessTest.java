package com.ce.bootstrap.desktop.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.ce.bootstrap.desktop.lock.BootstrapProcessLock;
import com.ce.bootstrap.desktop.logging.OperationalLog;

class BootstrapProcessTest {

    private static final String FIXTURE = "UnitProbe9!";
    private static final String OVERLAY_DB = "overlay-db";
    private static final String OVERLAY_JWT = "overlay-jwt";
    private static final String OVERLAY_MAIL = "overlay-mail";

    @Test
    void exitCodeZeroMeansCreated() {
        ProcessExecutionResult result = runProbe("0");
        assertEquals(0, result.exitCode());
        assertEquals(BootstrapExitInterpreter.Status.CREATED, result.status());
        assertTrue(result.createdNewAdmin());
        assertEquals("El proceso informó que el administrador fue creado.", result.safeMessage());
        assertTrue(result.technicalNote().contains("stdoutLineas=1"));
        assertTrue(result.technicalNote().contains("stderrLineas=1"));
        assertFalse(result.technicalNote().contains("event=probe"));
        assertFalse(result.technicalNote().contains("stderr-ok"));
        assertFalse(result.safeMessage().contains("event=probe"));
    }

    @Test
    void exitCodeTwoMeansSkippedWithoutCreatingUser() {
        ProcessExecutionResult result = runProbe("2");
        assertEquals(2, result.exitCode());
        assertEquals(BootstrapExitInterpreter.Status.SKIPPED, result.status());
        assertFalse(result.createdNewAdmin());
        assertTrue(result.safeMessage().contains("No se creó otro usuario"));
        assertFalse(result.safeMessage().contains("event=probe"));
    }

    @Test
    void exitCodeOneMeansFailed() {
        ProcessExecutionResult result = runProbe("1");
        assertEquals(1, result.exitCode());
        assertEquals(BootstrapExitInterpreter.Status.FAILED, result.status());
        assertFalse(result.createdNewAdmin());
        assertEquals("La inicialización no se completó.", result.safeMessage());
    }

    @Test
    void unexpectedExitCodeIsNotSuccess() {
        ProcessExecutionResult result = runProbe("9");
        assertEquals(9, result.exitCode());
        assertEquals(BootstrapExitInterpreter.Status.UNEXPECTED, result.status());
        assertFalse(result.createdNewAdmin());
        assertEquals("El proceso terminó con un código no esperado.", result.safeMessage());
    }

    @Test
    void commandUsesOnlyBootstrapProfileAndNoPasswordArguments() {
        List<String> command = BootstrapCommand.build(Path.of("java"), Path.of("backend.jar"));
        assertEquals(List.of(
            "java",
            "-jar",
            "backend.jar",
            "--spring.profiles.active=bootstrap"), command);
        assertEquals("bootstrap", BootstrapCommand.PROFILE);
        assertTrue(command.stream().noneMatch(arg -> arg.toLowerCase().contains("password")));
        assertTrue(command.stream().noneMatch(arg -> arg.contains("prod")));
    }

    @Test
    void inheritedSecretsAreRemovedAndSystemRootIsKept(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        String systemRoot = "C:\\Windows";
        char[] password = FIXTURE.toCharArray();
        Map<String, String> environment = new HashMap<>();
        environment.put("SystemRoot", systemRoot);
        environment.put("WINDIR", systemRoot);
        environment.put("TEMP", "C:\\Temp");
        environment.put("PATH", "C:\\secret-tools;" + systemRoot + "\\System32");
        environment.put("DB_PASSWORD", OVERLAY_DB);
        environment.put("JWT_SECRET", OVERLAY_JWT);
        environment.put("MAIL_PASSWORD", OVERLAY_MAIL);
        environment.put("TOKEN_ACCESO", "overlay-token");
        environment.put("USERNAME", "operador");

        ProcessEnvironmentFactory.isolate(environment, request(dir, config, password, Duration.ofSeconds(5)));

        assertEquals(systemRoot, environment.get("SystemRoot"));
        assertEquals("C:\\Temp", environment.get("TEMP"));
        assertEquals(systemRoot + "\\System32", environment.get("PATH"));
        assertEquals("bootstrap", environment.get(ProcessEnvironmentFactory.PROFILE_KEY));
        assertEquals(config.toAbsolutePath().toString(), environment.get(ProcessEnvironmentFactory.CONFIG_KEY));
        assertTrue(FIXTURE.equals(environment.get(ProcessEnvironmentFactory.PASSWORD_KEY)));
        assertTrue(cleared(password));
        assertFalse(environment.containsKey("DB_PASSWORD"));
        assertFalse(environment.containsKey("JWT_SECRET"));
        assertFalse(environment.containsKey("MAIL_PASSWORD"));
        assertFalse(environment.containsKey("TOKEN_ACCESO"));
        assertFalse(environment.containsKey("USERNAME"));
        assertFalse(environment.get("PATH").toLowerCase().contains("secret-tools"));
        for (String key : environment.keySet()) {
            assertTrue(ProcessEnvironmentFactory.isExplicitOrSystem(key), key);
        }

        ProcessEnvironmentFactory.scrub(environment);
        assertFalse(environment.containsKey(ProcessEnvironmentFactory.PASSWORD_KEY));
        assertFalse(environment.containsKey(ProcessEnvironmentFactory.USERNAME_KEY));
        assertFalse(environment.containsKey(ProcessEnvironmentFactory.EMAIL_KEY));
        assertTrue(environment.values().stream().noneMatch(value -> value != null && value.contains(FIXTURE)));
    }

    @Test
    void missingSystemRootDropsInheritedSecrets(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        Map<String, String> environment = new HashMap<>();
        environment.put("DB_PASSWORD", OVERLAY_DB);
        environment.put("JWT_SECRET", OVERLAY_JWT);
        environment.put("MAIL_PASSWORD", OVERLAY_MAIL);

        BootstrapLaunchException rejected = assertThrows(
            BootstrapLaunchException.class,
            () -> ProcessEnvironmentFactory.isolate(environment, request(dir, config, "x".toCharArray(), Duration.ofSeconds(2))));
        assertEquals("Falta SystemRoot para iniciar Java en Windows.", rejected.getMessage());
        assertTrue(environment.isEmpty());
    }

    @Test
    void childProcessDropsOverlaySecretsAndKeepsBootstrapProfile(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        char[] password = FIXTURE.toCharArray();
        Map<String, String> overlay = new HashMap<>();
        overlay.put("DB_PASSWORD", OVERLAY_DB);
        overlay.put("DB_URL", "jdbc:mysql://localhost/no-usar");
        overlay.put("DB_USERNAME", "overlay-user");
        overlay.put("JWT_SECRET", OVERLAY_JWT);
        overlay.put("MAIL_PASSWORD", OVERLAY_MAIL);
        overlay.put("MAIL_USERNAME", "overlay-mail-user");
        overlay.put("TOKEN_ACCESO", "overlay-token");
        overlay.put("PATH", "C:\\secret-tools;C:\\Windows\\System32");

        ProcessExecutionResult result = launcher(dir).execute(
            request(dir, config, password, Duration.ofSeconds(8)),
            probeCommand("env"),
            overlay,
            false);

        assertEquals(0, result.exitCode());
        assertEquals("El proceso informó que el administrador fue creado.", result.safeMessage());
        assertTrue(result.technicalNote().contains("stdoutLineas=1"));
        assertTrue(result.technicalNote().contains("stderrLineas=1"));
        assertFalse(result.technicalNote().contains("CANARY-STDOUT"));
        assertFalse(result.technicalNote().contains("CANARY-STDERR"));
        assertFalse(result.safeMessage().contains(OVERLAY_DB));
        assertFalse(result.safeMessage().contains(OVERLAY_JWT));
        assertFalse(result.safeMessage().contains(OVERLAY_MAIL));
        assertFalse(result.safeMessage().contains(FIXTURE));
        assertFalse(result.technicalNote().contains(OVERLAY_DB));
        assertFalse(result.technicalNote().contains(OVERLAY_JWT));
        assertFalse(result.technicalNote().contains(OVERLAY_MAIL));
        assertFalse(result.technicalNote().contains(FIXTURE));
        assertFalse(result.technicalNote().contains("secret-tools"));
        assertTrue(cleared(password));
    }

    @Test
    void stdoutAndStderrStayOutOfTheUiResult(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        ProcessExecutionResult result = launcher(dir)
            .execute(request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)), probeCommand("streams"));

        assertEquals(0, result.exitCode());
        assertEquals("El proceso informó que el administrador fue creado.", result.safeMessage());
        assertTrue(result.technicalNote().contains("stdoutLineas=1"));
        assertTrue(result.technicalNote().contains("stderrLineas=1"));
        assertTrue(result.technicalNote().contains("lectura=completa"));
        assertFalse(result.technicalNote().contains("CANARY-STDOUT"));
        assertFalse(result.technicalNote().contains("CANARY-STDERR"));
        assertFalse(result.safeMessage().contains("CANARY"));
    }

    @Test
    void missingPathsAreRejectedBeforeAnyProcess(@TempDir Path dir) throws Exception {
        Path java = javaBin();
        Path jar = Files.createTempFile(dir, "backend", ".jar");
        Path config = Files.createTempFile(dir, "local", ".properties");
        BootstrapProcessLauncher launcher = launcher(dir);

        assertEquals(BootstrapProcessLauncher.MISSING_REQUEST,
            assertThrows(BootstrapLaunchException.class, () -> launcher.launch(null)).getMessage());
        assertEquals(BootstrapProcessLauncher.MISSING_JAVA,
            assertThrows(BootstrapLaunchException.class,
                () -> launcher.launch(request(dir, Path.of("java-ausente.exe"), jar, config, "x".toCharArray(), Duration.ofSeconds(2)))).getMessage());
        assertEquals(BootstrapProcessLauncher.MISSING_JAR,
            assertThrows(BootstrapLaunchException.class,
                () -> launcher.launch(request(dir, java, Path.of("jar-ausente.jar"), config, "x".toCharArray(), Duration.ofSeconds(2)))).getMessage());
        assertEquals(BootstrapProcessLauncher.MISSING_CONFIG,
            assertThrows(BootstrapLaunchException.class,
                () -> launcher.launch(request(dir, java, jar, Path.of("config-ausente.properties"), "x".toCharArray(), Duration.ofSeconds(2)))).getMessage());
        assertEquals(BootstrapProcessLauncher.MISSING_WORKDIR,
            assertThrows(BootstrapLaunchException.class,
                () -> launcher.launch(request(Path.of("directorio-ausente"), java, jar, config, "x".toCharArray(), Duration.ofSeconds(2)))).getMessage());
        assertFalse(launcher.isRunning());
    }

    @Test
    void secondLaunchIsRejectedWhileTheFirstIsRunning(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        BootstrapProcessLauncher launcher = launcher(dir);
        LaunchRequest request = request(dir, config, FIXTURE.toCharArray(), Duration.ofSeconds(8));
        AtomicReference<ProcessExecutionResult> first = new AtomicReference<>();
        Thread worker = new Thread(() -> first.set(launcher.execute(request, probeCommand("sleep", "4000"))));
        worker.start();

        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (!launcher.isRunning() && System.nanoTime() < deadline) {
            Thread.sleep(15);
        }
        assertTrue(launcher.isRunning());
        BootstrapLaunchException rejected = assertThrows(
            BootstrapLaunchException.class,
            () -> launcher.execute(request, probeCommand("0")));
        assertEquals(BootstrapProcessLauncher.INSTANCE_BUSY, rejected.getMessage());

        worker.join(10_000);
        assertEquals(0, first.get().exitCode());
        assertEquals(BootstrapExitInterpreter.Status.CREATED, first.get().status());
        assertFalse(launcher.isRunning());
    }

    @Test
    void extensiveOutputIsCountedAndNotShown(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        ProcessExecutionResult result = launcher(dir)
            .execute(request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)), probeCommand("flood"));

        assertEquals(0, result.exitCode());
        assertTrue(result.technicalNote().contains("truncado=true"));
        assertTrue(result.technicalNote().contains("stdoutLineas=250"));
        assertTrue(result.technicalNote().contains("stderrLineas=1"));
        assertFalse(result.technicalNote().contains("linea 0"));
        assertFalse(result.technicalNote().contains("linea 249"));
        assertFalse(result.technicalNote().contains("CANARY-STDERR"));
        assertFalse(result.safeMessage().contains("linea"));
    }

    @Test
    void timeoutAndStartFailureReleaseTheLock(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        BootstrapProcessLauncher launcher = launcher(dir);
        LaunchRequest request = request(dir, config, "x".toCharArray(), Duration.ofMillis(400));

        ProcessExecutionResult timedOut = launcher.execute(request, probeCommand("sleep", "5000"));
        assertEquals(1, timedOut.exitCode());
        assertEquals(BootstrapExitInterpreter.Status.FAILED, timedOut.status());
        assertFalse(timedOut.createdNewAdmin());
        assertEquals("La inicialización no se completó.", timedOut.safeMessage());
        assertEquals(BootstrapProcessLauncher.TIMEOUT_NOTE, timedOut.technicalNote());
        assertFalse(launcher.isRunning());

        ProcessExecutionResult recovered = launcher.execute(
            request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)),
            probeCommand("0"));
        assertEquals(0, recovered.exitCode());
        assertFalse(launcher.isRunning());

        ProcessExecutionResult missing = launcher.execute(
            request(dir, config, "x".toCharArray(), Duration.ofSeconds(3)),
            List.of("ejecutable-inexistente-d2"));
        assertEquals(1, missing.exitCode());
        assertEquals(BootstrapExitInterpreter.Status.FAILED, missing.status());
        assertEquals(BootstrapProcessLauncher.START_NOTE, missing.technicalNote());
        assertFalse(missing.safeMessage().contains("ejecutable-inexistente"));
        assertFalse(launcher.isRunning());

        ProcessExecutionResult afterError = launcher.execute(
            request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)),
            probeCommand("2"));
        assertEquals(2, afterError.exitCode());
        assertFalse(afterError.createdNewAdmin());
        assertFalse(launcher.isRunning());
    }

    @Test
    void systemRootFailureReleasesTheLock(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        BootstrapProcessLauncher launcher = launcher(dir);
        Map<String, String> poisoned = new HashMap<>();
        poisoned.put("DB_PASSWORD", OVERLAY_DB);
        poisoned.put("JWT_SECRET", OVERLAY_JWT);

        BootstrapLaunchException rejected = assertThrows(
            BootstrapLaunchException.class,
            () -> launcher.execute(
                request(dir, config, FIXTURE.toCharArray(), Duration.ofSeconds(3)),
                probeCommand("0"),
                poisoned,
                true));
        assertEquals("Falta SystemRoot para iniciar Java en Windows.", rejected.getMessage());
        assertFalse(launcher.isRunning());

        ProcessExecutionResult recovered = launcher.execute(
            request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)),
            probeCommand("0"));
        assertEquals(0, recovered.exitCode());
        assertFalse(launcher.isRunning());
    }

    @Test
    void interruptedWaitReleasesTheLock(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        BootstrapProcessLauncher launcher = launcher(dir);
        AtomicReference<ProcessExecutionResult> result = new AtomicReference<>();
        Thread worker = new Thread(() -> result.set(launcher.execute(
            request(dir, config, "x".toCharArray(), Duration.ofSeconds(15)),
            probeCommand("sleep", "8000"))));
        worker.start();

        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (!launcher.isRunning() && System.nanoTime() < deadline) {
            Thread.sleep(15);
        }
        assertTrue(launcher.isRunning());
        worker.interrupt();
        worker.join(10_000);

        assertFalse(launcher.isRunning());
        assertEquals(1, result.get().exitCode());
        assertEquals(BootstrapExitInterpreter.Status.FAILED, result.get().status());
        assertFalse(result.get().createdNewAdmin());
        assertEquals(BootstrapProcessLauncher.INTERRUPT_NOTE, result.get().technicalNote());

        ProcessExecutionResult recovered = launcher.execute(
            request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)),
            probeCommand("0"));
        assertEquals(0, recovered.exitCode());
    }

    @Test
    void controllerStaysIdleAfterARejectedSubmit(@TempDir Path dir) throws Exception {
        BootstrapProcessLauncher launcher = launcher(dir);
        try (BootstrapLaunchController controller = new BootstrapLaunchController(launcher)) {
            ExecutionException rejected = assertThrows(
                ExecutionException.class,
                () -> controller.submit(null).get(5, TimeUnit.SECONDS));
            assertTrue(rejected.getCause() instanceof BootstrapLaunchException);
            assertFalse(controller.isBusy());
            assertFalse(launcher.isRunning());
        }
    }

    @Test
    void twoLaunchersCannotHoldTheSameProcessLock(@TempDir Path dir) throws Exception {
        Path config = Files.createTempFile(dir, "local", ".properties");
        Path lockFile = dir.resolve("runtime").resolve("shared.lock");
        AtomicInteger creations = new AtomicInteger();
        BootstrapProcessLauncher first = new BootstrapProcessLauncher(
            () -> {
                creations.incrementAndGet();
                return new BootstrapProcessLock(lockFile);
            },
            new OperationalLog(dir.resolve("logs").resolve("a.log")));
        BootstrapProcessLauncher second = new BootstrapProcessLauncher(
            () -> {
                creations.incrementAndGet();
                return new BootstrapProcessLock(lockFile);
            },
            new OperationalLog(dir.resolve("logs").resolve("b.log")));

        AtomicReference<ProcessExecutionResult> held = new AtomicReference<>();
        Thread worker = new Thread(() -> held.set(first.execute(
            request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)),
            probeCommand("sleep", "2500"))));
        worker.start();

        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (!first.isRunning() && System.nanoTime() < deadline) {
            Thread.sleep(15);
        }
        assertTrue(first.isRunning());
        BootstrapLaunchException rejected = assertThrows(
            BootstrapLaunchException.class,
            () -> second.execute(request(dir, config, "x".toCharArray(), Duration.ofSeconds(3)), probeCommand("0")));
        assertEquals(BootstrapProcessLock.BUSY_MESSAGE, rejected.getMessage());
        assertFalse(second.isRunning());

        worker.join(10_000);
        assertEquals(0, held.get().exitCode());
        ProcessExecutionResult after = second.execute(
            request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)),
            probeCommand("2"));
        assertEquals(2, after.exitCode());
        assertTrue(creations.get() >= 3);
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

    private static ProcessExecutionResult runProbe(String mode) {
        try {
            Path dir = Files.createTempDirectory("ce-d31-probe");
            Path config = Files.createTempFile(dir, "local", ".properties");
            return launcher(dir).execute(
                request(dir, config, "x".toCharArray(), Duration.ofSeconds(8)),
                probeCommand(mode));
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }

    private static BootstrapProcessLauncher launcher(Path dir) {
        return new BootstrapProcessLauncher(
            () -> new BootstrapProcessLock(dir.resolve("runtime").resolve("bootstrap.lock")),
            new OperationalLog(dir.resolve("logs").resolve("bootstrap-desktop.log")));
    }

    private static LaunchRequest request(Path dir, Path config, char[] password, Duration timeout) {
        return request(dir, javaBin(), dir.resolve("no-se-ejecuta.jar"), config, password, timeout);
    }

    private static LaunchRequest request(
            Path dir, Path java, Path jar, Path config, char[] password, Duration timeout) {
        return new LaunchRequest(java, jar, config, dir, "admin", "admin@example.com", password, true, timeout);
    }

    private static List<String> probeCommand(String... args) {
        java.util.ArrayList<String> command = new java.util.ArrayList<>();
        command.add(javaBin().toString());
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(ProbeProcess.class.getName());
        command.addAll(List.of(args));
        return command;
    }

    private static Path javaBin() {
        Path home = Path.of(System.getProperty("java.home"), "bin");
        Path exe = home.resolve("java.exe");
        if (Files.isRegularFile(exe)) {
            return exe;
        }
        return home.resolve("java");
    }
}
