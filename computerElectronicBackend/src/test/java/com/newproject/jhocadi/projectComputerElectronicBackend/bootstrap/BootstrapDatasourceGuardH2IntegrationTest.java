package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;

/**
 * Integración del guard con un driver JDBC real, pero solo H2 en memoria.
 * No usa MariaDB, XAMPP ni ninguna base de la máquina. Confirma que
 * {@code getCatalog()} del driver entrega el nombre que el guard compara.
 */
class BootstrapDatasourceGuardH2IntegrationTest {

    /** H2 con el nombre de la base en minúsculas (el guard exige minúsculas ASCII). */
    private static DataSource h2(String name) {
        return new DriverManagerDataSource(
            "jdbc:h2:mem:" + name + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE", "sa", "");
    }

    /** H2 por defecto: el catálogo del driver sale en MAYÚSCULAS. */
    private static DataSource h2Upper(String name) {
        return new DriverManagerDataSource("jdbc:h2:mem:" + name + ";MODE=MySQL", "sa", "");
    }

    private static BootstrapDatasourceGuard guard(DataSource ds, String expectedOrNull) {
        MockEnvironment env = new MockEnvironment();
        if (expectedOrNull != null) {
            env.setProperty(BootstrapDatasourceGuard.EXPECTED_SCHEMA_PROPERTY, expectedOrNull);
        }
        return new BootstrapDatasourceGuard(ds, env);
    }

    @Test
    @DisplayName("H2 ce_acme_it con esperado ce_acme_it: permite")
    void coincide() {
        assertThatCode(() -> guard(h2("ce_acme_it"), "ce_acme_it").assertExpectedSchema())
            .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("H2 ce_acme_it con esperado distinto: bloquea")
    void noCoincide() {
        assertThatThrownBy(() -> guard(h2("ce_acme_it"), "ce_otra_it").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("ce_acme_it")
            .hasMessageContaining("ce_otra_it");
    }

    @Test
    @DisplayName("H2 computer_electronic sin propiedad: permite (transición)")
    void ausenteComputerElectronic() {
        assertThatCode(() -> guard(h2("computer_electronic"), null).assertExpectedSchema())
            .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("H2 con otro nombre y sin propiedad: bloquea")
    void ausenteOtroNombre() {
        assertThatThrownBy(() -> guard(h2("ce_acme_it"), null).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("app.bootstrap.expected-schema");
    }

    @Test
    @DisplayName("H2 solarfishdb: bloquea con y sin propiedad")
    void solarfishdb() {
        assertThatThrownBy(() -> guard(h2("solarfishdb"), "ce_acme_it").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("solarfishdb");
        assertThatThrownBy(() -> guard(h2("solarfishdb"), null).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("solarfishdb");
    }

    @Test
    @DisplayName("H2 con nombre de schema de sistema: bloquea")
    void schemaDeSistema() {
        assertThatThrownBy(() -> guard(h2("test"), "ce_acme_it").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("schema de sistema");
    }

    @Test
    @DisplayName("Catálogo H2 en mayúsculas: no se convierte a minúsculas, bloquea aunque el nombre coincida")
    void catalogoEnMayusculasBloquea() {
        assertThatThrownBy(() -> guard(h2Upper("ce_acme_it"), "ce_acme_it").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("CE_ACME_IT")
            .hasMessageContaining("convención");
    }

    @Test
    @DisplayName("Catálogo H2 COMPUTER_ELECTRONIC en mayúsculas sin propiedad: bloquea")
    void catalogoLegacyEnMayusculasBloquea() {
        assertThatThrownBy(() -> guard(h2Upper("computer_electronic"), null).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("convención");
    }

    @Test
    @DisplayName("Catálogo H2 SOLARFISHDB en mayúsculas: sigue bloqueado como prohibido")
    void solarfishdbEnMayusculas() {
        assertThatThrownBy(() -> guard(h2Upper("solarfishdb"), "ce_acme_it").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("solarfishdb");
    }

    @Test
    @DisplayName("Esperado con mayúsculas contra H2 en minúsculas: inválido (no se convierte)")
    void esperadoConMayusculas() {
        assertThatThrownBy(() -> guard(h2("ce_acme_it"), "CE_ACME_IT").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("no es válida");
    }

    @Test
    @DisplayName("Propiedad vacía con H2 válido: bloquea")
    void vacia() {
        assertThatThrownBy(() -> guard(h2("ce_acme_it"), "").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("vacía");
    }
}
