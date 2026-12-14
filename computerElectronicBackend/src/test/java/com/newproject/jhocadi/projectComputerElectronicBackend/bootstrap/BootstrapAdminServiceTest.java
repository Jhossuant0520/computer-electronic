package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap.BootstrapDatasourceGuard.BootstrapDatasourceException;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryUsuario;

@ExtendWith(MockitoExtension.class)
class BootstrapAdminServiceTest {

    @Mock
    private repositoryUsuario usuarioRepo;
    @Mock
    private repositoryRolUsuario rolRepo;
    @Mock
    private BootstrapDatasourceGuard datasourceGuard;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private BootstrapAdminService service;
    private modelRolUsuario adminRol;

    @BeforeEach
    void setUp() {
        service = new BootstrapAdminService(usuarioRepo, rolRepo, passwordEncoder, datasourceGuard);
        adminRol = new modelRolUsuario();
        adminRol.setIdRol(1);
        adminRol.setNombreRol("ADMIN");
        org.mockito.Mockito.lenient().doNothing().when(datasourceGuard).assertComputerElectronicOnly();
    }

    private BootstrapAdminCredentials creds(String user, String email, String pass) {
        return new BootstrapAdminCredentials(user, email, pass.toCharArray(), true);
    }

    @Test
    @DisplayName("Sin administradores: crea exactamente uno con rol ADMIN por nombre")
    void creaPrimerAdmin() {
        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminRol));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenReturn(0L);
        when(usuarioRepo.findByNombreUsuario("ceo")).thenReturn(Optional.empty());
        when(usuarioRepo.findByEmail("ceo@ce.local")).thenReturn(Optional.empty());
        when(usuarioRepo.save(any(modelUsuario.class))).thenAnswer(inv -> {
            modelUsuario u = inv.getArgument(0);
            u.setIdUsuario(1);
            return u;
        });

        BootstrapAdminResult result = service.createFirstAdmin(creds("ceo", "ceo@ce.local", "SecretPass1!"));

        assertThat(result.status()).isEqualTo(BootstrapAdminResult.Status.CREATED);
        assertThat(result.exitCode()).isZero();
        ArgumentCaptor<modelUsuario> captor = ArgumentCaptor.forClass(modelUsuario.class);
        verify(usuarioRepo).save(captor.capture());
        modelUsuario saved = captor.getValue();
        assertThat(saved.getRol().getNombreRol()).isEqualTo("ADMIN");
        assertThat(saved.isEmailVerificado()).isTrue();
        assertThat(saved.isActivo()).isTrue();
        assertThat(saved.getPasswordUsuario()).startsWith("$2");
        assertThat(passwordEncoder.matches("SecretPass1!", saved.getPasswordUsuario())).isTrue();
        verify(datasourceGuard).assertComputerElectronicOnly();
    }

    @Test
    @DisplayName("Con administrador existente: no crea otro; exitCode=2")
    void noCreaSiYaHayAdmin() {
        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminRol));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenReturn(1L);

        BootstrapAdminResult result = service.createFirstAdmin(creds("ceo", "ceo@ce.local", "SecretPass1!"));

        assertThat(result.status()).isEqualTo(BootstrapAdminResult.Status.SKIPPED_ALREADY_EXISTS);
        assertThat(result.exitCode()).isEqualTo(2);
        verify(usuarioRepo, never()).save(any());
    }

    @Test
    @DisplayName("Sin rol ADMIN: falla controlada")
    void fallaSinRolAdmin() {
        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.empty());

        BootstrapAdminResult result = service.createFirstAdmin(creds("ceo", "ceo@ce.local", "SecretPass1!"));

        assertThat(result.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        assertThat(result.exitCode()).isEqualTo(1);
        assertThat(result.message()).contains("ADMIN");
        verify(usuarioRepo, never()).save(any());
    }

    @Test
    @DisplayName("Sin credenciales / password débil: no crea registros")
    void sinCredencialesNoCrea() {
        BootstrapAdminResult missing = service.createFirstAdmin(null);
        assertThat(missing.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        verify(usuarioRepo, never()).save(any());

        BootstrapAdminResult shortPass = service.createFirstAdmin(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", "Short1!".toCharArray(), true));
        assertThat(shortPass.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);

        BootstrapAdminResult noUpper = service.createFirstAdmin(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", "secretpass1!".toCharArray(), true));
        assertThat(noUpper.message()).containsIgnoringCase("mayúscula");

        BootstrapAdminResult noSpecial = service.createFirstAdmin(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", "SecretPass1".toCharArray(), true));
        assertThat(noSpecial.message()).containsIgnoringCase("especial");

        verify(usuarioRepo, never()).save(any());
    }

    @Test
    @DisplayName("Sin confirmación de control del correo: no crea")
    void sinConfirmacionCorreo() {
        BootstrapAdminResult result = service.createFirstAdmin(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", "SecretPass1!".toCharArray(), false));
        assertThat(result.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        verify(usuarioRepo, never()).save(any());
    }

    @Test
    @DisplayName("Username duplicado: no modifica usuarios")
    void usernameDuplicado() {
        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminRol));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenReturn(0L);
        when(usuarioRepo.findByNombreUsuario("ceo")).thenReturn(Optional.of(new modelUsuario()));

        BootstrapAdminResult result = service.createFirstAdmin(creds("ceo", "ceo@ce.local", "SecretPass1!"));

        assertThat(result.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        verify(usuarioRepo, never()).save(any());
    }

    @Test
    @DisplayName("Correo duplicado: no modifica usuarios")
    void correoDuplicado() {
        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminRol));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenReturn(0L);
        when(usuarioRepo.findByNombreUsuario("ceo")).thenReturn(Optional.empty());
        when(usuarioRepo.findByEmail("ceo@ce.local")).thenReturn(Optional.of(new modelUsuario()));

        BootstrapAdminResult result = service.createFirstAdmin(creds("ceo", "ceo@ce.local", "SecretPass1!"));

        assertThat(result.status()).isEqualTo(BootstrapAdminResult.Status.FAILED);
        verify(usuarioRepo, never()).save(any());
    }

    @Test
    @DisplayName("Contraseña solo BCrypt; limpia el buffer de char[]")
    void passwordSoloBcryptYLimpiaBuffer() {
        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminRol));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenReturn(0L);
        when(usuarioRepo.findByNombreUsuario("ceo")).thenReturn(Optional.empty());
        when(usuarioRepo.findByEmail("ceo@ce.local")).thenReturn(Optional.empty());
        when(usuarioRepo.save(any(modelUsuario.class))).thenAnswer(inv -> {
            modelUsuario u = inv.getArgument(0);
            u.setIdUsuario(9);
            return u;
        });

        char[] pass = "SecretPass1!".toCharArray();
        BootstrapAdminCredentials credentials =
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", pass, true);

        service.createFirstAdmin(credentials);

        ArgumentCaptor<modelUsuario> captor = ArgumentCaptor.forClass(modelUsuario.class);
        verify(usuarioRepo).save(captor.capture());
        assertThat(captor.getValue().getPasswordUsuario()).startsWith("$2a$");
        assertThat(new String(pass)).isEqualTo("\0".repeat(pass.length));
    }

    @Test
    @DisplayName("Resolución de rol por nombre vía lock, no por id numérico fijo")
    void resuelveRolPorNombre() {
        modelRolUsuario adminConIdDistinto = new modelRolUsuario();
        adminConIdDistinto.setIdRol(99);
        adminConIdDistinto.setNombreRol("ADMIN");

        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminConIdDistinto));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenReturn(0L);
        when(usuarioRepo.findByNombreUsuario("ceo")).thenReturn(Optional.empty());
        when(usuarioRepo.findByEmail("ceo@ce.local")).thenReturn(Optional.empty());
        AtomicReference<modelUsuario> saved = new AtomicReference<>();
        when(usuarioRepo.save(any(modelUsuario.class))).thenAnswer(inv -> {
            modelUsuario u = inv.getArgument(0);
            u.setIdUsuario(1);
            saved.set(u);
            return u;
        });

        service.createFirstAdmin(creds("ceo", "ceo@ce.local", "SecretPass1!"));

        assertThat(saved.get().getRol().getIdRol()).isEqualTo(99);
        assertThat(saved.get().getRol().getNombreRol()).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("Guard bloquea solarfishdb: propaga excepción sin consultas de negocio")
    void guardBloqueaAntesDeNegocio() {
        doThrow(new BootstrapDatasourceException("bloqueado solarfishdb"))
            .when(datasourceGuard).assertComputerElectronicOnly();

        assertThatThrownBy(() -> service.createFirstAdmin(creds("ceo", "ceo@ce.local", "SecretPass1!")))
            .isInstanceOf(BootstrapDatasourceException.class)
            .hasMessageContaining("solarfishdb");
        verify(rolRepo, never()).findByNombreRolForUpdate(any());
        verify(usuarioRepo, never()).save(any());
    }

    @Test
    @DisplayName("Lock no adquirido: propaga BootstrapAdminException (rollback) sin crear")
    void lockNoAdquirido() {
        when(rolRepo.findByNombreRolForUpdate("ADMIN"))
            .thenThrow(new PessimisticLockingFailureException("lock wait"));

        char[] pass = "SecretPass1!".toCharArray();
        BootstrapAdminCredentials credentials =
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", pass, true);

        assertThatThrownBy(() -> service.createFirstAdmin(credentials))
            .isInstanceOf(BootstrapAdminException.class)
            .hasMessageContaining("bloqueo");
        verify(usuarioRepo, never()).save(any());
        assertThat(new String(pass)).isEqualTo("\0".repeat("SecretPass1!".length()));
    }

    @Test
    @DisplayName("Error de persistencia: propaga excepción para rollback; sin resultado CREATED")
    void persistenciaPropagaParaRollback() {
        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminRol));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenReturn(0L);
        when(usuarioRepo.findByNombreUsuario("ceo")).thenReturn(Optional.empty());
        when(usuarioRepo.findByEmail("ceo@ce.local")).thenReturn(Optional.empty());
        when(usuarioRepo.save(any(modelUsuario.class)))
            .thenThrow(new DataIntegrityViolationException("duplicate"));

        char[] pass = "SecretPass1!".toCharArray();
        BootstrapAdminCredentials credentials =
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", pass, true);

        assertThatThrownBy(() -> service.createFirstAdmin(credentials))
            .isInstanceOf(BootstrapAdminException.class)
            .hasMessageContaining("integridad");
        assertThat(new String(pass)).isEqualTo("\0".repeat("SecretPass1!".length()));
    }

    @Test
    @DisplayName("PESSIMISTIC_WRITE sigue declarado en el repositorio")
    void lockPesimistaSigueImplementado() throws Exception {
        var method = repositoryRolUsuario.class.getMethod("findByNombreRolForUpdate", String.class);
        var lock = method.getAnnotation(org.springframework.data.jpa.repository.Lock.class);
        assertThat(lock).isNotNull();
        assertThat(lock.value()).isEqualTo(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    @DisplayName("Dos solicitudes simultáneas en la misma JVM: solo una creación")
    void dosSolicitudesMismaJvm() throws Exception {
        AtomicInteger saves = new AtomicInteger();
        AtomicInteger adminCount = new AtomicInteger(0);

        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminRol));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenAnswer(inv -> (long) adminCount.get());
        when(usuarioRepo.findByNombreUsuario(any())).thenReturn(Optional.empty());
        when(usuarioRepo.findByEmail(any())).thenReturn(Optional.empty());
        when(usuarioRepo.save(any(modelUsuario.class))).thenAnswer(inv -> {
            adminCount.set(1);
            saves.incrementAndGet();
            modelUsuario u = inv.getArgument(0);
            u.setIdUsuario(saves.get());
            return u;
        });

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<BootstrapAdminResult>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return service.createFirstAdmin(creds("ceo" + idx, "ceo" + idx + "@ce.local", "SecretPass1!"));
            }));
        }
        start.countDown();
        List<BootstrapAdminResult> results = new ArrayList<>();
        for (Future<BootstrapAdminResult> f : futures) {
            results.add(f.get(10, TimeUnit.SECONDS));
        }
        pool.shutdownNow();

        long created = results.stream().filter(r -> r.status() == BootstrapAdminResult.Status.CREATED).count();
        long skipped = results.stream()
            .filter(r -> r.status() == BootstrapAdminResult.Status.SKIPPED_ALREADY_EXISTS).count();
        assertThat(created).isEqualTo(1);
        assertThat(skipped).isEqualTo(1);
        assertThat(saves.get()).isEqualTo(1);
        verify(usuarioRepo, times(1)).save(any());
    }
}
