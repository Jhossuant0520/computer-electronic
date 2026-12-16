package com.newproject.jhocadi.projectComputerElectronicBackend.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Flyway no forma parte del runtime. Las migraciones viven en db/flyway
 * y solo las aplica el perfil Maven db-migrate.
 */
class FlywayRuntimeDisabledTest {

    @Test
    void flywayIsNotOnTheApplicationClasspath() {
        assertThatThrownBy(() -> Class.forName("org.flywaydb.core.Flyway"))
            .isInstanceOf(ClassNotFoundException.class);
    }

    @Test
    void springDoesNotEnableFlywayAndMigrationsStayInDbFlyway() throws Exception {
        String app = resource("/application.properties");
        assertThat(app).contains("spring.flyway.enabled=false");
        assertThat(app).contains("spring.jpa.hibernate.ddl-auto=none");
        assertThat(app).contains("spring.sql.init.mode=never");
        assertThat(app).doesNotContain("classpath:db/migration");

        String baseline = resource("/db/flyway/V1__baseline_computer_electronic.sql");
        assertThat(baseline).contains("CREATE TABLE `roles`");
        assertThat(baseline).doesNotContain("INSERT INTO");

        String roles = resource("/db/flyway/V2__seed_required_roles.sql");
        assertThat(roles).contains("(1, 'ADMIN', 'Administrador')");
        assertThat(roles).contains("(2, 'USUARIO', 'Usuario normal')");

        assertThat(getClass().getResource("/db/migration/V1__fase1_gestion_comercial.sql")).isNotNull();
        assertThat(getClass().getResource("/db/migration/V19__cuentas_por_pagar.sql")).isNotNull();
    }

    private static String resource(String path) throws Exception {
        try (InputStream in = FlywayRuntimeDisabledTest.class.getResourceAsStream(path)) {
            assertThat(in).as(path).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
