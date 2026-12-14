package com.newproject.jhocadi.projectComputerElectronicBackend.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryRolUsuario;
import com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo.repositoryUsuario;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

@ExtendWith(MockitoExtension.class)
class BootstrapAdminNoPasswordInLogsTest {

    @Mock
    private repositoryUsuario usuarioRepo;
    @Mock
    private repositoryRolUsuario rolRepo;
    @Mock
    private BootstrapDatasourceGuard datasourceGuard;

    private ListAppender<ILoggingEvent> listAppender;
    private Logger serviceLogger;

    @BeforeEach
    void setUp() {
        serviceLogger = (Logger) LoggerFactory.getLogger(BootstrapAdminService.class);
        listAppender = new ListAppender<>();
        listAppender.start();
        serviceLogger.addAppender(listAppender);
        org.mockito.Mockito.doNothing().when(datasourceGuard).assertComputerElectronicOnly();
    }

    @AfterEach
    void tearDown() {
        serviceLogger.detachAppender(listAppender);
    }

    @Test
    @DisplayName("La contraseña en claro no aparece en logs del servicio")
    void passwordNoEnLogs() {
        modelRolUsuario adminRol = new modelRolUsuario();
        adminRol.setIdRol(1);
        adminRol.setNombreRol("ADMIN");

        when(rolRepo.findByNombreRolForUpdate("ADMIN")).thenReturn(Optional.of(adminRol));
        when(usuarioRepo.countByRol_NombreRol("ADMIN")).thenReturn(0L);
        when(usuarioRepo.findByNombreUsuario("ceo")).thenReturn(Optional.empty());
        when(usuarioRepo.findByEmail("ceo@ce.local")).thenReturn(Optional.empty());
        when(usuarioRepo.save(any(modelUsuario.class))).thenAnswer(inv -> {
            modelUsuario u = inv.getArgument(0);
            u.setIdUsuario(1);
            return u;
        });

        String plain = "SuperSecretPass99!";
        BootstrapAdminService service =
            new BootstrapAdminService(usuarioRepo, rolRepo, new BCryptPasswordEncoder(), datasourceGuard);
        service.createFirstAdmin(
            new BootstrapAdminCredentials("ceo", "ceo@ce.local", plain.toCharArray(), true));

        String all = listAppender.list.stream()
            .map(ILoggingEvent::getFormattedMessage)
            .reduce("", (a, b) -> a + "\n" + b);

        assertThat(all).doesNotContain(plain);
        assertThat(all).doesNotContain("$2a$"); // no volcar hash completo
    }
}
