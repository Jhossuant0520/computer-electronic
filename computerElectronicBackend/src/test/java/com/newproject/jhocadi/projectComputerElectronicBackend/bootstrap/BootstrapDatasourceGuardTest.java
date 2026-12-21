package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;

@ExtendWith(MockitoExtension.class)
class BootstrapDatasourceGuardTest {

    private static final String PROP = BootstrapDatasourceGuard.EXPECTED_SCHEMA_PROPERTY;

    @Mock
    private DataSource dataSource;
    @Mock
    private Connection connection;
    @Mock
    private DatabaseMetaData metaData;

    /** URL y catálogo reportados por la conexión simulada. */
    private void stubConnection(String url, String catalog) throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getURL()).thenReturn(url);
        when(connection.getCatalog()).thenReturn(catalog);
    }

    private void stubSameSchema(String schema) throws SQLException {
        stubConnection("jdbc:mysql://localhost:3306/" + schema + "?useSSL=false", schema);
    }

    private BootstrapDatasourceGuard guard(String expectedOrNull) {
        MockEnvironment env = new MockEnvironment();
        if (expectedOrNull != null) {
            env.setProperty(PROP, expectedOrNull);
        }
        return new BootstrapDatasourceGuard(dataSource, env);
    }

    // ---------- propiedad definida ----------

    @Test
    @DisplayName("Propiedad definida y coincide: permite")
    void definidaCoincide() throws Exception {
        stubSameSchema("ce_acme");
        assertThatCode(() -> guard("ce_acme").assertExpectedSchema()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Propiedad definida: solo se recortan los espacios laterales")
    void definidaRecortaEspacios() throws Exception {
        stubSameSchema("ce_acme");
        assertThatCode(() -> guard("  ce_acme ").assertExpectedSchema()).doesNotThrowAnyException();
    }

    // ---------- comparación exacta, sin conversión de mayúsculas (H-1) ----------

    @ParameterizedTest
    @ValueSource(strings = {"CE_ACME", "Ce_Acme", "ce_Acme"})
    @DisplayName("Real con mayúsculas y esperado en minúsculas: bloquea (Linux distingue mayúsculas)")
    void realConMayusculasBloquea(String real) throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/" + real, real);
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("convención");
    }

    @Test
    @DisplayName("Real con mayúsculas y propiedad ausente: bloquea (incluso COMPUTER_ELECTRONIC)")
    void realConMayusculasSinPropiedad() throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/COMPUTER_ELECTRONIC", "COMPUTER_ELECTRONIC");
        assertThatThrownBy(() -> guard(null).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("convención");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CE_ACME", "Ce_Acme"})
    @DisplayName("Esperado con mayúsculas: inválido (no se convierte) y sin abrir conexión")
    void esperadoConMayusculasInvalido(String expected) {
        assertThatThrownBy(() -> guard(expected).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("no es válida");
        verifyNoInteractions(dataSource);
    }

    @Test
    @DisplayName("Catálogo y URL difieren solo en mayúsculas: bloquea")
    void catalogoYUrlDifierenEnMayusculas() throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/CE_ACME", "ce_acme");
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("no coincide con el de la URL");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SolarFishDB", "SOLARFISHDB", "MySQL", "Information_Schema", "SYS", "Test"})
    @DisplayName("Real prohibido o de sistema con otra capitalización: sigue bloqueado")
    void prohibidoConOtraCapitalizacion(String real) throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/" + real, real);
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .satisfiesAnyOf(
                ex -> assertThat(ex).hasMessageContaining("solarfishdb"),
                ex -> assertThat(ex).hasMessageContaining("schema de sistema"));
    }

    // ---------- Unicode: U+212A y similares (H-2) ----------

    @Test
    @DisplayName("Real con U+212A (signo Kelvin) no se convierte en 'k': bloquea")
    void realConKelvinNoEsAscii() throws Exception {
        // Con toLowerCase(Locale.ROOT) U+212A pasaría a 'k' y coincidiría con "ce_kacme".
        String real = "ce_\u212Aacme";
        stubConnection("jdbc:mysql://localhost:3306/" + real, real);
        assertThatThrownBy(() -> guard("ce_kacme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("convención");
    }

    @Test
    @DisplayName("Real con U+212A y propiedad ausente: bloquea")
    void realConKelvinSinPropiedad() throws Exception {
        String real = "computer_electronic\u212A";
        stubConnection("jdbc:mysql://localhost:3306/" + real, real);
        assertThatThrownBy(() -> guard(null).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ce_\u212Aacme", "\u212Aacme", "ce_acm\u00E9", "ce_acme\u0130", "ce_\u017Facme",
        "ce_\uFF41cme"})
    @DisplayName("Esperado con Unicode (U+212A, é, İ, ſ, fullwidth): inválido sin abrir conexión")
    void esperadoConUnicodeInvalido(String expected) {
        assertThatThrownBy(() -> guard(expected).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("no es válida");
        verifyNoInteractions(dataSource);
    }

    @Test
    @DisplayName("sanitize reemplaza Unicode antes de cualquier conversión y conserva mayúsculas ASCII")
    void sanitizeReemplazaUnicodeSinConvertir() {
        assertThat(BootstrapDatasourceGuard.sanitize("ce_\u212Aacme")).isEqualTo("ce_?acme");
        assertThat(BootstrapDatasourceGuard.sanitize("\u212A")).isEqualTo("?");
        assertThat(BootstrapDatasourceGuard.sanitize("ce_acme\u0130")).isEqualTo("ce_acme?");
        assertThat(BootstrapDatasourceGuard.sanitize("\u017F")).isEqualTo("?");
        assertThat(BootstrapDatasourceGuard.sanitize("CE_Acme")).isEqualTo("CE_Acme");
        assertThat(BootstrapDatasourceGuard.sanitize(" ce acme ")).isEqualTo("?ce?acme?");
        assertThat(BootstrapDatasourceGuard.sanitize("a\uD83D\uDE00b")).isEqualTo("a?b"); // un punto de código fuera del BMP = un '?'
        assertThat(BootstrapDatasourceGuard.sanitize("   ")).isNull();
        assertThat(BootstrapDatasourceGuard.sanitize(null)).isNull();
    }

    @Test
    @DisplayName("Propiedad definida igual a computer_electronic: permite (sin aviso legacy)")
    void definidaComputerElectronic() throws Exception {
        stubSameSchema("computer_electronic");
        assertThatCode(() -> guard("computer_electronic").assertExpectedSchema()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Propiedad definida y no coincide: bloquea")
    void definidaNoCoincide() throws Exception {
        stubSameSchema("otra_db");
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("otra_db")
            .hasMessageContaining("ce_acme");
    }

    @Test
    @DisplayName("Propiedad definida a un schema y real computer_electronic: no hay fallback, bloquea")
    void definidaNoUsaFallback() throws Exception {
        stubSameSchema("computer_electronic");
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class);
    }

    // ---------- propiedad ausente (transición) ----------

    @Test
    @DisplayName("Propiedad ausente y real computer_electronic: permite (transición)")
    void ausenteComputerElectronic() throws Exception {
        stubSameSchema("computer_electronic");
        assertThatCode(() -> guard(null).assertExpectedSchema()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Propiedad ausente y real otro schema: bloquea y pide definirla")
    void ausenteOtroSchema() throws Exception {
        stubSameSchema("ce_acme");
        assertThatThrownBy(() -> guard(null).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("ce_acme")
            .hasMessageContaining(PROP);
    }

    // ---------- propiedad vacía / inválida ----------

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t"})
    @DisplayName("Propiedad vacía: inválida y no abre conexión")
    void vacia(String value) {
        assertThatThrownBy(() -> guard(value).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("vacía");
        verifyNoInteractions(dataSource);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a-b", "a/b", "a;b", "a b", "a.b", "1abc", "_abc", "ce_acme?x=1", "ce_acme/",
        "${NO_RESUELTO}", "ñandu",
        "a23456789012345678901234567890123456789012345678901234567890123456"
    })
    @DisplayName("Propiedad con formato inválido: bloquea sin abrir conexión")
    void formatoInvalido(String value) {
        assertThatThrownBy(() -> guard(value).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class);
        verifyNoInteractions(dataSource);
    }

    @ParameterizedTest
    @ValueSource(strings = {"solarfishdb", "SolarFishDB", "mysql", "information_schema",
        "performance_schema", "sys", "test"})
    @DisplayName("Propiedad igual a solarfishdb o schema de sistema: bloquea sin abrir conexión")
    void esperadoVetado(String value) {
        assertThatThrownBy(() -> guard(value).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("no puede ser el schema esperado");
        verifyNoInteractions(dataSource);
    }

    // ---------- schema real vetado ----------

    @Test
    @DisplayName("Real solarfishdb: bloquea aunque el esperado sea válido")
    void bloqueaSolarfishdb() throws Exception {
        stubSameSchema("solarfishdb");
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("solarfishdb");
    }

    @Test
    @DisplayName("Real solarfishdb con propiedad ausente: bloquea")
    void bloqueaSolarfishdbSinPropiedad() throws Exception {
        stubSameSchema("solarfishdb");
        assertThatThrownBy(() -> guard(null).assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("solarfishdb");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mysql", "information_schema", "performance_schema", "sys", "test"})
    @DisplayName("Real schema de sistema: bloquea")
    void bloqueaSchemasDeSistema(String system) throws Exception {
        stubSameSchema(system);
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("schema de sistema");
    }

    // ---------- schema real: catálogo, schema, URL ----------

    @Test
    @DisplayName("Catálogo y URL discrepan: bloquea")
    void catalogoYUrlDiscrepan() throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/ce_acme", "otra_db");
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("no coincide con el de la URL");
    }

    @Test
    @DisplayName("Catálogo nulo: usa getSchema() como fallback")
    void fallbackASchema() throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/ce_acme", null);
        when(connection.getSchema()).thenReturn("ce_acme");
        assertThatCode(() -> guard("ce_acme").assertExpectedSchema()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Catálogo nulo y getSchema() discrepa de la URL: bloquea")
    void fallbackASchemaDiscrepa() throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/ce_acme", null);
        when(connection.getSchema()).thenReturn("otra_db");
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class);
    }

    @Test
    @DisplayName("Catálogo nulo y getSchema() falla: bloquea (no se puede identificar)")
    void fallbackFalla() throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/ce_acme", null);
        when(connection.getSchema()).thenThrow(new SQLException("no soportado"));
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("No se pudo identificar");
    }

    @Test
    @DisplayName("Catálogo y schema vacíos: bloquea aunque la URL tenga nombre")
    void sinCatalogoNiSchema() throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/ce_acme", "");
        when(connection.getSchema()).thenReturn(null);
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("No se pudo identificar");
    }

    @Test
    @DisplayName("URL no parseable con catálogo válido: continúa con el catálogo")
    void urlNoParseableUsaCatalogo() throws Exception {
        stubConnection("jdbc:h2:mem:ce_acme;MODE=MySQL", "ce_acme");
        assertThatCode(() -> guard("ce_acme").assertExpectedSchema()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("URL nula con catálogo válido: continúa con el catálogo")
    void urlNulaUsaCatalogo() throws Exception {
        stubConnection(null, "ce_acme");
        assertThatCode(() -> guard("ce_acme").assertExpectedSchema()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Error al leer metadatos: bloquea sin exponer la causa")
    void errorDeConexion() throws Exception {
        when(dataSource.getConnection()).thenThrow(new SQLException("Access denied password=Secreta1"));
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageNotContaining("Secreta1")
            .hasMessageNotContaining("Access denied");
    }

    @Test
    @DisplayName("DataSource nulo: bloquea")
    void dataSourceNulo() {
        assertThatThrownBy(() -> new BootstrapDatasourceGuard(null, new MockEnvironment())
            .assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class);
    }

    // ---------- seguridad de mensajes ----------

    @Test
    @DisplayName("Los mensajes no incluyen la URL JDBC ni sus parámetros")
    void mensajesSinUrl() throws Exception {
        stubConnection("jdbc:mysql://db.interna:3306/otra_db?user=root&password=Secreta1", "otra_db");
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageNotContaining("db.interna")
            .hasMessageNotContaining("Secreta1")
            .hasMessageNotContaining("jdbc:");
    }

    @Test
    @DisplayName("Nombres con caracteres extraños se sanean en el mensaje")
    void nombreExtranoSaneado() throws Exception {
        stubConnection("jdbc:mysql://localhost:3306/x", "x\nFAKE event=ok");
        assertThatThrownBy(() -> guard("ce_acme").assertExpectedSchema())
            .isInstanceOf(BootstrapDatasourceException.class);
        assertThat(BootstrapDatasourceGuard.sanitize("x\nFAKE event=ok")).isEqualTo("x?FAKE?event?ok");
        assertThat(BootstrapDatasourceGuard.sanitize(" ")).isNull();
    }

    // ---------- extractSchemaName ----------

    @Test
    @DisplayName("URL vacía / inválida: sin schema")
    void urlVaciaOInvalida() {
        assertThat(BootstrapDatasourceGuard.extractSchemaName(null)).isNull();
        assertThat(BootstrapDatasourceGuard.extractSchemaName("")).isNull();
        assertThat(BootstrapDatasourceGuard.extractSchemaName("jdbc:mysql://localhost:3306/")).isNull();
        assertThat(BootstrapDatasourceGuard.extractSchemaName("not-a-jdbc-url")).isNull();
    }

    @Test
    @DisplayName("extractSchemaName: variantes MySQL/MariaDB")
    void extractSchemaVariantes() {
        assertThat(BootstrapDatasourceGuard.extractSchemaName(
            "jdbc:mysql://127.0.0.1:3306/computer_electronic")).isEqualTo("computer_electronic");
        assertThat(BootstrapDatasourceGuard.extractSchemaName(
            "jdbc:mysql://127.0.0.1:3306/solarfishdb")).isEqualTo("solarfishdb");
        assertThat(BootstrapDatasourceGuard.extractSchemaName(
            "jdbc:mariadb://db:3307/ce_acme?useSSL=false&x=1")).isEqualTo("ce_acme");
        assertThat(BootstrapDatasourceGuard.extractSchemaName(
            "jdbc:mysql://[::1]:3306/ce_acme/")).isEqualTo("ce_acme");
        assertThat(BootstrapDatasourceGuard.extractSchemaName(
            "jdbc:mysql://h/ce_acme;opt=1")).isEqualTo("ce_acme");
    }

    // ---------- Service no toca repositorios si el guard falla ----------

    @Test
    @DisplayName("Servicio propaga guard y no toca repositorios de negocio")
    void servicioNoInvocaReposSiGuardFalla() {
        BootstrapDatasourceGuard guard = mock(BootstrapDatasourceGuard.class);
        org.mockito.Mockito.doThrow(new BootstrapDatasourceException("blocked solarfishdb"))
            .when(guard).assertExpectedSchema();

        var usuarioRepo = mock(com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryUsuario.class);
        var rolRepo = mock(com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryRolUsuario.class);

        BootstrapAdminService service = new BootstrapAdminService(
            usuarioRepo,
            rolRepo,
            new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(),
            guard);

        assertThatThrownBy(() -> service.createFirstAdmin(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", "SecretPass1!".toCharArray(), true)))
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("solarfishdb");
        verify(guard).assertExpectedSchema();
        verify(rolRepo, never()).findByNombreRolForUpdate(org.mockito.ArgumentMatchers.any());
        verify(usuarioRepo, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
