package com.newproject.jhocadi.projectComputerElectronicBackend.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.io.ClassPathResource;

import com.newproject.jhocadi.projectComputerElectronicBackend.ProjectRegisterComputerBackendApplication;
import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard;

/**
 * Endurecimiento de configuración CE: sin fallback solarfishdb, sin passwords
 * versionados, ddl/init seguros. Sin conexión a MySQL real de PC1.
 */
class ConfigurationHardeningTest {

    private static String classpathText(String name) throws Exception {
        try (InputStream in = new ClassPathResource(name).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    @DisplayName("application.properties: sin solarfishdb ni password/JWT por defecto")
    void applicationPropertiesSinFallbacksPeligrosos() throws Exception {
        String text = classpathText("application.properties");
        // Sin asignación JDBC con default (ni menciones operativas de bases heredadas)
        assertThat(text).doesNotContain("DB_PASSWORD:admin");
        assertThat(text).doesNotContain("DB_URL:jdbc:");
        assertThat(text).doesNotContain("localhost:3306/solarfish");
        assertThat(text).contains("spring.datasource.url=${DB_URL}");
        assertThat(text).contains("spring.datasource.username=${DB_USERNAME}");
        assertThat(text).contains("spring.datasource.password=${DB_PASSWORD}");
        assertThat(text).contains("spring.jpa.hibernate.ddl-auto=none");
        assertThat(text).contains("spring.sql.init.mode=never");
        assertThat(text).contains("spring.jpa.defer-datasource-initialization=false");
        assertThat(text).contains("app.security.jwt.secret=${JWT_SECRET}");
        assertThat(text).doesNotContain("JWT_SECRET:clave");
    }

    @Test
    @DisplayName("application-bootstrap.properties: invariantes de seguridad")
    void bootstrapInvariantes() throws Exception {
        String text = classpathText("application-bootstrap.properties");
        assertThat(text).contains("spring.jpa.hibernate.ddl-auto=none");
        assertThat(text).contains("spring.sql.init.mode=never");
        assertThat(text).contains("spring.jpa.defer-datasource-initialization=false");
        assertThat(text).contains("spring.main.web-application-type=none");
        assertThat(text).doesNotContain("ddl-auto=update");
    }

    @Test
    @DisplayName("application-prod.properties: credenciales y DDL sin defaults débiles")
    void prodRequisitosConservados() throws Exception {
        String text = classpathText("application-prod.properties");
        assertThat(text).contains("spring.datasource.url=${DB_URL}");
        assertThat(text).contains("spring.datasource.username=${DB_USERNAME}");
        assertThat(text).contains("spring.datasource.password=${DB_PASSWORD}");
        assertThat(text).contains("app.security.jwt.secret=${JWT_SECRET}");
        assertThat(text).contains("spring.jpa.hibernate.ddl-auto=none");
        assertThat(text).contains("spring.sql.init.mode=never");
        assertThat(text).doesNotContain("solarfishdb");
        assertThat(text).doesNotContain(":admin}");
    }

    @Test
    @DisplayName("Placeholder JDBC sin valor: el arranque falla (sin BD real)")
    void ausenciaUrlJdbcImpideArranque() {
        // CLI tiene precedencia sobre application-local del CWD.
        // Placeholder sin resolver → fallo de contexto (no MySQL de PC1).
        assertThatThrownBy(() -> {
            SpringApplication app = new SpringApplication(ProjectRegisterComputerBackendApplication.class);
            app.setLogStartupInfo(false);
            app.run(
                "--spring.main.web-application-type=none",
                "--spring.main.banner-mode=off",
                "--spring.main.register-shutdown-hook=false",
                "--logging.level.root=OFF",
                "--spring.config.import=optional:file:./nonexistent-ce-r55721.properties",
                "--spring.datasource.url=${MUST_NOT_RESOLVE_R55721}",
                "--spring.datasource.username=x",
                "--spring.datasource.password=y",
                "--app.security.jwt.secret=test-jwt-secret-at-least-thirty-two-chars"
            );
        }).isInstanceOf(Exception.class);
    }

    @Test
    @DisplayName("Guard: constantes de schema autorizadas y bloqueadas")
    void guardConstantes() {
        assertThat(BootstrapDatasourceGuard.EXPECTED_SCHEMA_PROPERTY).isEqualTo("app.bootstrap.expected-schema");
        assertThat(BootstrapDatasourceGuard.LEGACY_DEFAULT_SCHEMA).isEqualTo("computer_electronic");
        assertThat(BootstrapDatasourceGuard.FORBIDDEN_SCHEMA).isEqualTo("solarfishdb");
        assertThat(BootstrapDatasourceGuard.SYSTEM_SCHEMAS)
            .containsExactlyInAnyOrder("mysql", "information_schema", "performance_schema", "sys", "test");
    }

    @Test
    @DisplayName("Properties: placeholders obligatorios")
    void propertiesParseables() throws Exception {
        Properties props = new Properties();
        try (InputStream in = new ClassPathResource("application.properties").getInputStream()) {
            props.load(in);
        }
        assertThat(props.getProperty("spring.datasource.url")).isEqualTo("${DB_URL}");
        assertThat(props.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("none");
        assertThat(props.getProperty("spring.sql.init.mode")).isEqualTo("never");
    }
}
