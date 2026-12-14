package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;

@ExtendWith(MockitoExtension.class)
class BootstrapDatasourceGuardTest {

    @Mock
    private DataSource dataSource;
    @Mock
    private Connection connection;
    @Mock
    private DatabaseMetaData metaData;

    private void stubUrl(String url) throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getURL()).thenReturn(url);
    }

    @Test
    @DisplayName("computer_electronic: permite continuar")
    void permiteComputerElectronic() throws Exception {
        stubUrl("jdbc:mysql://localhost:3306/computer_electronic?useSSL=false");
        new BootstrapDatasourceGuard(dataSource).assertComputerElectronicOnly();
    }

    @Test
    @DisplayName("solarfishdb: bloquea")
    void bloqueaSolarfishdb() throws Exception {
        stubUrl("jdbc:mysql://localhost:3306/solarfishdb");
        assertThatThrownBy(() -> new BootstrapDatasourceGuard(dataSource).assertComputerElectronicOnly())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("solarfishdb");
    }

    @Test
    @DisplayName("otra base: bloquea")
    void bloqueaOtraBase() throws Exception {
        stubUrl("jdbc:mysql://localhost:3306/otra_db");
        assertThatThrownBy(() -> new BootstrapDatasourceGuard(dataSource).assertComputerElectronicOnly())
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("otra_db");
    }

    @Test
    @DisplayName("URL vacía / inválida: bloquea")
    void bloqueaUrlVaciaOInvalida() {
        assertThat(BootstrapDatasourceGuard.extractSchemaName(null)).isNull();
        assertThat(BootstrapDatasourceGuard.extractSchemaName("")).isNull();
        assertThat(BootstrapDatasourceGuard.extractSchemaName("jdbc:mysql://localhost:3306/")).isNull();
        assertThat(BootstrapDatasourceGuard.extractSchemaName("not-a-jdbc-url")).isNull();

        DataSource emptyDs = mock(DataSource.class);
        // resolveJdbcUrl will throw when connection fails — simulate null URL via extract
        assertThatThrownBy(() -> {
            DataSource ds = mock(DataSource.class);
            Connection c = mock(Connection.class);
            DatabaseMetaData m = mock(DatabaseMetaData.class);
            when(ds.getConnection()).thenReturn(c);
            when(c.getMetaData()).thenReturn(m);
            when(m.getURL()).thenReturn("");
            new BootstrapDatasourceGuard(ds).assertComputerElectronicOnly();
        }).isInstanceOf(BootstrapDatasourceException.class);
    }

    @Test
    @DisplayName("extractSchemaName no depende de application-local.properties")
    void extractSchemaIndependiente() {
        assertThat(BootstrapDatasourceGuard.extractSchemaName(
            "jdbc:mysql://127.0.0.1:3306/computer_electronic"))
            .isEqualTo("computer_electronic");
        assertThat(BootstrapDatasourceGuard.extractSchemaName(
            "jdbc:mysql://127.0.0.1:3306/solarfishdb"))
            .isEqualTo("solarfishdb");
    }

    @Test
    @DisplayName("Servicio propaga guard y no toca repositorios de negocio")
    void servicioNoInvocaReposSiGuardFalla() {
        BootstrapDatasourceGuard guard = mock(BootstrapDatasourceGuard.class);
        org.mockito.Mockito.doThrow(new BootstrapDatasourceException("blocked solarfishdb"))
            .when(guard).assertComputerElectronicOnly();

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
        verify(guard).assertComputerElectronicOnly();
        verify(rolRepo, never()).findByNombreRolForUpdate(org.mockito.ArgumentMatchers.any());
        verify(usuarioRepo, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
