package com.newproject.jhocadi.projectComputerElectronicBackend.repository.AccesRepo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.newproject.jhocadi.projectComputerElectronicBackend.model.AccesModel.modelRolUsuario;

import jakarta.persistence.LockModeType;

public interface repositoryRolUsuario extends JpaRepository<modelRolUsuario, Integer> {

    Optional<modelRolUsuario> findByNombreRol(String nombreRol);

    /**
     * Bloqueo pesimista de la fila del rol (exclusión entre transacciones/procesos
     * en motores que lo soporten, p. ej. InnoDB). Sin tablas nuevas ni migraciones.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM modelRolUsuario r WHERE r.nombreRol = :nombreRol")
    Optional<modelRolUsuario> findByNombreRolForUpdate(@Param("nombreRol") String nombreRol);
}
