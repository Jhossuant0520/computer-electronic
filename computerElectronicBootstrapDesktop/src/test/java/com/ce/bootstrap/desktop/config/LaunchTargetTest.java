package com.ce.bootstrap.desktop.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.ce.bootstrap.desktop.process.BootstrapCommand;
import com.ce.bootstrap.desktop.process.BootstrapProcessLauncher;
import com.ce.bootstrap.desktop.process.LaunchRequest;
import com.ce.bootstrap.desktop.process.ProcessEnvironmentFactory;

class LaunchTargetTest {

    @AfterEach
    void clearHomeOverride() {
        System.clearProperty(DesktopPaths.HOME_PROPERTY);
    }

    @Test
    void installLayoutResolvesJarAndConfigWithoutPersonalPaths(@TempDir Path foreignDir) throws Exception {
        Path home = foreignDir.resolve("ce-bootstrap-install");
        Path backend = home.resolve(DesktopPaths.BACKEND_DIR);
        Files.createDirectories(backend);
        Path jar = backend.resolve(DesktopPaths.BACKEND_JAR_NAME);
        Path config = backend.resolve(DesktopPaths.LOCAL_CONFIG_NAME);
        Files.writeString(jar, "jar-placeholder");
        Files.writeString(config, "spring.datasource.url=jdbc:mysql://localhost:3306/computer_electronic\n");

        System.setProperty(DesktopPaths.HOME_PROPERTY, home.toString());

        assertEquals(home.toAbsolutePath().normalize(), DesktopPaths.installHome());
        assertEquals(backend.toAbsolutePath().normalize(), DesktopPaths.workingDirectory().toAbsolutePath().normalize());
        assertEquals(jar.toAbsolutePath().normalize(), DesktopPaths.backendJar().toAbsolutePath().normalize());
        assertEquals(config.toAbsolutePath().normalize(), DesktopPaths.localConfigFile().toAbsolutePath().normalize());
        assertEquals(home.resolve(DesktopPaths.LOG_DIR).resolve(DesktopPaths.LOG_FILE_NAME), DesktopPaths.logFile());
        assertFalse(DesktopPaths.backendJar().toString().contains("Documents\\Computer&Electronic"));
        assertFalse(DesktopPaths.localConfigFile().toString().toLowerCase().contains("jhossuan"));

        LaunchTarget target = LaunchTarget.production();
        char[] password = "x".toCharArray();
        LaunchRequest request = target.request("admin", "admin@example.com", password, true);
        BootstrapProcessLauncher.validate(request);
        assertEquals(Duration.ofMinutes(3), request.timeout());

        List<String> command = BootstrapCommand.build(request.javaExecutable(), request.backendJar());
        assertEquals("--spring.profiles.active=bootstrap", command.get(3));
        assertTrue(command.stream().noneMatch(arg -> arg.toLowerCase().contains("password")));

        Map<String, String> environment = new HashMap<>();
        environment.put("SystemRoot", System.getenv("SystemRoot"));
        environment.put("DB_PASSWORD", "no-debe-pasar");
        ProcessEnvironmentFactory.isolate(environment, request);
        assertEquals("bootstrap", environment.get(ProcessEnvironmentFactory.PROFILE_KEY));
        assertFalse(environment.containsKey("DB_PASSWORD"));
        ProcessEnvironmentFactory.scrub(environment);
    }

    @Test
    void fromInstallHomeWorksEvenIfTheJvmCwdIsElsewhere(@TempDir Path foreignDir) throws Exception {
        Path home = foreignDir.resolve("portable-home");
        Path backend = home.resolve(DesktopPaths.BACKEND_DIR);
        Files.createDirectories(backend);
        Files.writeString(backend.resolve(DesktopPaths.BACKEND_JAR_NAME), "jar");
        Files.writeString(backend.resolve(DesktopPaths.LOCAL_CONFIG_NAME), "key=value");

        Path elsewhere = foreignDir.resolve("otro-directorio");
        Files.createDirectories(elsewhere);
        String previous = System.getProperty("user.dir");
        try {
            System.setProperty("user.dir", elsewhere.toString());
            LaunchTarget target = LaunchTarget.fromInstallHome(home);
            assertTrue(Files.isRegularFile(target.backendJar()));
            assertTrue(Files.isRegularFile(target.localConfigFile()));
            assertEquals(backend.toAbsolutePath().normalize(), target.workingDirectory().toAbsolutePath().normalize());
            assertFalse(target.backendJar().startsWith(elsewhere));
        } finally {
            System.setProperty("user.dir", previous);
        }
    }
}
