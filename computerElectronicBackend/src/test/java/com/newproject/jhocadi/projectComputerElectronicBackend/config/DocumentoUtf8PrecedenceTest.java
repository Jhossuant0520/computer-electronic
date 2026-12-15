package com.newproject.jhocadi.projectComputerElectronicBackend.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;

import com.newproject.jhocadi.projectComputerElectronicBackend.ProjectRegisterComputerBackendApplication;

/**
 * Precedencia real de arranque: el entorno se captura en
 * {@link ApplicationEnvironmentPreparedEvent}, después de los
 * {@code EnvironmentPostProcessor}, y el refresco se aborta antes de abrir
 * una base de datos.
 */
class DocumentoUtf8PrecedenceTest {

    private static final String JAR_NAME = "Computer & Electronic Center S.A.S";

    @Test
    @DisplayName("sin archivo externo, la identidad del JAR se conserva")
    void sinArchivoExternoConservaIdentidadDelJar() throws Exception {
        Path missing = workFile("missing-" + System.nanoTime() + ".properties");
        Files.deleteIfExists(missing);

        ConfigurableEnvironment env = capture(importArg(missing));

        assertThat(env.getProperty("app.company.name")).isEqualTo(JAR_NAME);
        assertThat(env.getProperty("app.company.subtitle")).contains("\u2022");
        assertThat(env.getPropertySources().contains(DocumentoUtf8EnvironmentPostProcessor.EXTERNAL_SOURCE))
            .isFalse();
        assertThat(env.getPropertySources().contains(DocumentoUtf8EnvironmentPostProcessor.CLASSPATH_SOURCE))
            .isTrue();
    }

    @Test
    @DisplayName("UTF-8 externo: Niño")
    void archivoUtf8ProduceNino() throws Exception {
        Path file = workFile("utf8-nino.properties");
        Files.writeString(file, "app.company.name=Niño\n", StandardCharsets.UTF_8);

        ConfigurableEnvironment env = capture(importArg(file));

        assertThat(env.getProperty("app.company.name"))
            .as("sources=%s", sourceNames(env))
            .isEqualTo("Niño");
    }

    @Test
    @DisplayName("escape \\u00f1 del archivo externo")
    void escapeUnicodeProduceEne() throws Exception {
        Path file = workFile("escape-ene.properties");
        Files.writeString(file, "app.company.name=Ni\\u00f1o\n", StandardCharsets.US_ASCII);

        ConfigurableEnvironment env = capture(importArg(file));

        assertThat(env.getProperty("app.company.name")).isEqualTo("Niño");
    }

    @Test
    @DisplayName("el archivo externo sobrescribe el JAR, incluido app.software")
    void archivoExternoSobrescribeJarYSoftware() throws Exception {
        Path file = workFile("override.properties");
        Files.writeString(file, """
            app.company.name=Empresa Externa
            app.software.developed-by=Proveedor Externo
            app.frontend.base-url=https://externo.example
            """, StandardCharsets.UTF_8);

        ConfigurableEnvironment env = capture(importArg(file));

        assertThat(env.getProperty("app.company.name")).isEqualTo("Empresa Externa");
        assertThat(env.getProperty("app.software.developed-by")).isEqualTo("Proveedor Externo");
        assertThat(env.getProperty("app.frontend.base-url")).isEqualTo("https://externo.example");
        assertThat(env.getProperty("app.inventory.cost-policy")).isEqualTo("ULTIMO_COSTO");
        assertExternalBelowSystemAndAboveClasspath(env);
    }

    @Test
    @DisplayName("la variable de entorno gana al archivo externo")
    void variableDeEntornoGanaAlArchivo() throws Exception {
        Path file = workFile("env-vs-file.properties");
        Files.writeString(file, "app.company.name=DesdeArchivo\n", StandardCharsets.UTF_8);

        String output = runChild(file, "APP_COMPANY_NAME", "DesdeEntorno");

        assertThat(output).contains("NAME=DesdeEntorno");
    }

    @Test
    @DisplayName("la propiedad del sistema gana al archivo externo")
    void propiedadDeSistemaGanaAlArchivo() throws Exception {
        Path file = workFile("sys-vs-file.properties");
        Files.writeString(file, "app.company.name=DesdeArchivo\n", StandardCharsets.UTF_8);
        System.setProperty("app.company.name", "DesdeSistema");
        try {
            ConfigurableEnvironment env = capture(importArg(file));
            assertThat(env.getProperty("app.company.name")).isEqualTo("DesdeSistema");
            assertExternalBelowSystemAndAboveClasspath(env);
        } finally {
            System.clearProperty("app.company.name");
        }
    }

    @Test
    @DisplayName("el argumento de línea de comandos gana al archivo externo")
    void argumentoGanaAlArchivo() throws Exception {
        Path file = workFile("cli-vs-file.properties");
        Files.writeString(file, "app.company.name=DesdeArchivo\n", StandardCharsets.UTF_8);

        ConfigurableEnvironment env = capture(importArg(file), "--app.company.name=DesdeCli");

        assertThat(env.getProperty("app.company.name")).isEqualTo("DesdeCli");
        assertExternalBelowSystemAndAboveClasspath(env);
    }

    @Test
    @DisplayName("el lector UTF-8 rechaza un escape inválido y no devuelve claves")
    void lectorUtf8RechazaEscapeInvalido() throws Exception {
        Path file = workFile("reader-malformed.properties");
        Files.writeString(file, "app.company.name=\\uZZZZ\napp.company.email=parcial@example\n", StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> DocumentoUtf8EnvironmentPostProcessor.loadFile(file))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("No se pudo leer la configuración empresarial UTF-8");
    }

    @Test
    @DisplayName("archivo ilegible: el arranque falla y no aplica una identidad a medias")
    void archivoMalformadoFalla() throws Exception {
        Path file = workFile("malformed.properties");
        Files.writeString(file, "app.company.name=\\uZZZZ\n", StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> capture(importArg(file)))
            .matches(ex -> chainContains(ex, "Malformed \\uxxxx encoding")
                || chainContains(ex, "No se pudo leer la configuración empresarial UTF-8"));
    }

    @Test
    @DisplayName("perfil prod: ddl none y la identidad externa sigue aplicando")
    void perfilProd() throws Exception {
        Path file = workFile("prod.properties");
        Files.writeString(file, "app.company.name=Prod Externo\n", StandardCharsets.UTF_8);

        ConfigurableEnvironment env = capture(
            "--spring.profiles.active=prod",
            importArg(file));

        assertThat(env.getProperty("app.company.name")).isEqualTo("Prod Externo");
        assertThat(env.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("none");
        assertThat(env.getProperty("spring.sql.init.mode")).isEqualTo("never");
        assertThat(env.getActiveProfiles()).contains("prod");
    }

    @Test
    @DisplayName("perfil bootstrap: sin HTTP y la identidad externa sigue aplicando")
    void perfilBootstrap() throws Exception {
        Path file = workFile("bootstrap.properties");
        Files.writeString(file, "app.company.name=Boot Externo\n", StandardCharsets.UTF_8);

        ConfigurableEnvironment env = capture(
            "--spring.profiles.active=bootstrap",
            importArg(file));

        assertThat(env.getProperty("app.company.name")).isEqualTo("Boot Externo");
        assertThat(env.getProperty("spring.main.web-application-type")).isEqualTo("none");
        assertThat(env.getActiveProfiles()).contains("bootstrap");
    }

    @Test
    @DisplayName("dos arranques aislados no comparten la identidad")
    void dosConfiguracionesAisladas() throws Exception {
        Path first = workFile("isolated-a.properties");
        Path second = workFile("isolated-b.properties");
        Files.writeString(first, "app.company.name=Empresa A\n", StandardCharsets.UTF_8);
        Files.writeString(second, "app.company.name=Empresa B\n", StandardCharsets.UTF_8);

        String nameA = capture(importArg(first)).getProperty("app.company.name");
        String nameB = capture(importArg(second)).getProperty("app.company.name");

        assertThat(nameA).isEqualTo("Empresa A");
        assertThat(nameB).isEqualTo("Empresa B");
    }

    /**
     * Proceso hijo para una variable de entorno real. {@code args[0]} es el
     * archivo a importar.
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("falta archivo");
            System.exit(2);
        }
        ConfigurableEnvironment env = capture(importArg(Path.of(args[0])));
        System.out.println("NAME=" + env.getProperty("app.company.name"));
    }

    private static void assertExternalBelowSystemAndAboveClasspath(ConfigurableEnvironment env) {
        List<String> names = sourceNames(env);
        int external = names.indexOf(DocumentoUtf8EnvironmentPostProcessor.EXTERNAL_SOURCE);
        int classpath = names.indexOf(DocumentoUtf8EnvironmentPostProcessor.CLASSPATH_SOURCE);
        int environment = names.indexOf("systemEnvironment");
        int system = names.indexOf("systemProperties");
        assertThat(external).isGreaterThanOrEqualTo(0);
        assertThat(classpath).isGreaterThan(external);
        assertThat(environment).isGreaterThanOrEqualTo(0);
        assertThat(system).isGreaterThanOrEqualTo(0);
        assertThat(external).isGreaterThan(environment);
        assertThat(external).isGreaterThan(system);
        if (names.contains("commandLineArgs")) {
            assertThat(external).isGreaterThan(names.indexOf("commandLineArgs"));
        }
    }

    private static List<String> sourceNames(ConfigurableEnvironment env) {
        List<String> names = new ArrayList<>();
        for (PropertySource<?> source : env.getPropertySources()) {
            names.add(source.getName());
        }
        return names;
    }

    private static ConfigurableEnvironment capture(String... args) {
        SpringApplication app = new SpringApplication(ProjectRegisterComputerBackendApplication.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setRegisterShutdownHook(false);
        app.setBannerMode(Banner.Mode.OFF);
        app.setLogStartupInfo(false);
        app.setDefaultProperties(Map.of(
            "spring.autoconfigure.exclude",
            "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration",
            "app.bootstrap.exit-process",
            "false"));
        AtomicReference<ConfigurableEnvironment> captured = new AtomicReference<>();
        app.addListeners(new CaptureListener(captured));
        try {
            app.run(args);
        } catch (RuntimeException ex) {
            if (captured.get() == null || !causedByCapture(ex)) {
                throw ex;
            }
        }
        assertThat(captured.get())
            .as("el entorno debe capturarse tras los EnvironmentPostProcessor")
            .isNotNull();
        return captured.get();
    }

    private static boolean causedByCapture(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof CaptureException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean chainContains(Throwable ex, String text) {
        Throwable current = ex;
        while (current != null) {
            if (current.getMessage() != null && current.getMessage().contains(text)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String runChild(Path file, String envName, String envValue) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        ProcessBuilder builder = new ProcessBuilder(
            java,
            "-Dfile.encoding=UTF-8",
            "-Dspring.devtools.restart.enabled=false",
            "-cp",
            System.getProperty("java.class.path"),
            DocumentoUtf8PrecedenceTest.class.getName(),
            file.toAbsolutePath().toString());
        builder.environment().put(envName, envValue);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output;
        try (InputStream in = process.getInputStream()) {
            output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        int code = process.waitFor();
        assertThat(code).as(output).isZero();
        return output;
    }

    private static String importArg(Path file) {
        Path absolute = file.toAbsolutePath().normalize();
        Path cwd = Path.of("").toAbsolutePath().normalize();
        Path relative;
        try {
            relative = cwd.relativize(absolute);
        } catch (IllegalArgumentException ex) {
            relative = absolute;
        }
        String location = relative.toString().replace('\\', '/');
        if (!location.startsWith("./") && !location.startsWith("../") && !location.startsWith("/")) {
            location = "./" + location;
        }
        return "--spring.config.import=optional:file:" + location;
    }

    private static Path workFile(String name) throws Exception {
        Path dir = Path.of("target", "ce-utf8-it");
        Files.createDirectories(dir);
        return dir.resolve(name);
    }

    /**
     * Corre después de {@code EnvironmentPostProcessorApplicationListener}
     * para observar la precedencia ya aplicada.
     */
    private static final class CaptureListener
            implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

        private final AtomicReference<ConfigurableEnvironment> captured;

        private CaptureListener(AtomicReference<ConfigurableEnvironment> captured) {
            this.captured = captured;
        }

        @Override
        public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
            this.captured.set(event.getEnvironment());
            throw new CaptureException();
        }

        @Override
        public int getOrder() {
            return Ordered.LOWEST_PRECEDENCE;
        }
    }

    private static final class CaptureException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
