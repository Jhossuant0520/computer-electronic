package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import java.util.Properties;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryUsuario;

import jakarta.persistence.EntityManagerFactory;

/**
 * H2 embebido mínimo (solo entidades de acceso). Sin MySQL real ni schema completo.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = BootstrapAdminTransactionalRollbackTest.MinimalJpaConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BootstrapAdminTransactionalRollbackTest {

    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(
        basePackageClasses = {repositoryUsuario.class, repositoryRolUsuario.class})
    static class MinimalJpaConfig {

        @Bean
        DataSource dataSource() {
            return new EmbeddedDatabaseBuilder()
                .setType(EmbeddedDatabaseType.H2)
                .setName("computer_electronic_bootstrap_tx")
                .build();
        }

        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
            LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
            emf.setDataSource(dataSource);
            emf.setPackagesToScan(
                "com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel");
            emf.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            Properties props = new Properties();
            props.put("hibernate.hbm2ddl.auto", "create-drop");
            props.put("hibernate.dialect", "org.hibernate.dialect.H2Dialect");
            emf.setJpaProperties(props);
            return emf;
        }

        @Bean
        PlatformTransactionManager transactionManager(EntityManagerFactory emf) {
            return new JpaTransactionManager(emf);
        }

        @Bean
        BootstrapDatasourceGuard datasourceGuard() {
            BootstrapDatasourceGuard guard = mock(BootstrapDatasourceGuard.class);
            doNothing().when(guard).assertComputerElectronicOnly();
            return guard;
        }

        @Bean
        BCryptPasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder();
        }

        @Bean
        BootstrapAdminService bootstrapAdminService(
                repositoryUsuario usuarioRepo,
                repositoryRolUsuario rolRepo,
                BCryptPasswordEncoder passwordEncoder,
                BootstrapDatasourceGuard datasourceGuard) {
            return new BootstrapAdminService(usuarioRepo, rolRepo, passwordEncoder, datasourceGuard);
        }
    }

    @Autowired
    private BootstrapAdminService service;
    @Autowired
    private repositoryUsuario usuarioRepo;
    @Autowired
    private repositoryRolUsuario rolRepo;
    @Autowired
    private BootstrapDatasourceGuard datasourceGuard;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void seedAdminRole() {
        usuarioRepo.deleteAll();
        rolRepo.deleteAll();
        modelRolUsuario admin = new modelRolUsuario();
        admin.setNombreRol("ADMIN");
        admin.setDescripcionRol("Administrador");
        rolRepo.saveAndFlush(admin);
        doNothing().when(datasourceGuard).assertComputerElectronicOnly();
    }

    private BootstrapAdminCredentials creds(String user, String email) {
        return new BootstrapAdminCredentials(user, email, "SecretPass1!".toCharArray(), true);
    }

    @Test
    @DisplayName("Creación exitosa: CREATED + idempotencia SKIPPED")
    void creadoEIdempotente() {
        BootstrapAdminResult created = service.createFirstAdmin(creds("ceo", "ceo@ce.local"));
        assertThat(created.status()).isEqualTo(BootstrapAdminResult.Status.CREATED);
        assertThat(usuarioRepo.countByRol_NombreRol("ADMIN")).isEqualTo(1L);

        BootstrapAdminResult skipped = service.createFirstAdmin(creds("otro", "otro@ce.local"));
        assertThat(skipped.status()).isEqualTo(BootstrapAdminResult.Status.SKIPPED_ALREADY_EXISTS);
        assertThat(usuarioRepo.countByRol_NombreRol("ADMIN")).isEqualTo(1L);
    }

    @Test
    @DisplayName("BootstrapAdminException tras persistencia: rollback sin datos parciales")
    void excepcionTrasPersistenciaHaceRollback() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        modelRolUsuario adminRol = rolRepo.findByNombreRol("ADMIN").orElseThrow();

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            modelUsuario admin = modelUsuario.builder()
                .nombreUsuario("parcial")
                .email("parcial@ce.local")
                .passwordUsuario("$2a$10$rollbacktestxxxxxxxxxxxxxxxxxxxxxxx")
                .activo(true)
                .emailVerificado(true)
                .rol(adminRol)
                .build();
            usuarioRepo.saveAndFlush(admin);
            assertThat(usuarioRepo.findByNombreUsuario("parcial")).isPresent();
            throw new BootstrapAdminException(
                "Conflicto de integridad al persistir. No se creó el administrador.");
        })).isInstanceOf(BootstrapAdminException.class);

        assertThat(usuarioRepo.findByNombreUsuario("parcial")).isEmpty();
        assertThat(usuarioRepo.countByRol_NombreRol("ADMIN")).isZero();
    }

    @Test
    @DisplayName("RuntimeException post-save: rollback sin filas residuales")
    void runtimeTrasSaveHaceRollback() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        modelRolUsuario adminRol = rolRepo.findByNombreRol("ADMIN").orElseThrow();

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            modelUsuario admin = modelUsuario.builder()
                .nombreUsuario("postsave")
                .email("postsave@ce.local")
                .passwordUsuario("$2a$10$rollbacktestxxxxxxxxxxxxxxxxxxxxxxx")
                .activo(true)
                .emailVerificado(true)
                .rol(adminRol)
                .build();
            usuarioRepo.saveAndFlush(admin);
            throw new IllegalStateException("fallo simulado post-persistencia");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(usuarioRepo.findAll()).isEmpty();
    }

    @Test
    @DisplayName("Sin rol ADMIN: FAILED sin escrituras")
    void sinRolAdminSinEscrituras() {
        usuarioRepo.deleteAll();
        rolRepo.deleteAll();

        BootstrapAdminResult result = service.createFirstAdmin(creds("ceo", "ceo@ce.local"));
        assertThat(result.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        assertThat(result.message()).contains("ADMIN");
        assertThat(usuarioRepo.findAll()).isEmpty();
    }

    @Test
    @DisplayName("Guard falla: ninguna escritura")
    void guardFallaSinEscrituras() {
        doThrow(new BootstrapDatasourceException("bloqueado solarfishdb"))
            .when(datasourceGuard).assertComputerElectronicOnly();

        assertThatThrownBy(() -> service.createFirstAdmin(creds("ceo", "ceo@ce.local")))
            .isInstanceOf(BootstrapDatasourceException.class);

        assertThat(usuarioRepo.findAll()).isEmpty();
    }
}
