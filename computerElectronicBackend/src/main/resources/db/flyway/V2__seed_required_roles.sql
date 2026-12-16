-- Computer & Electronic — V2 roles mínimos de una instalación nueva
-- Sin usuarios y sin datos operativos.
--
-- Columnas reales de roles: id_rol INT PK AUTO_INCREMENT,
-- descripcion_rol VARCHAR(255) NULL, nombre_rol VARCHAR(255) NOT NULL UNIQUE.
--
-- IDs explícitos: el registro público resuelve USUARIO con findById(2)
-- y el bootstrap del primer ADMIN busca el rol por el nombre ADMIN.
-- descripcion_rol usa el texto del catálogo oficial (Administrador / Usuario normal).

INSERT INTO `roles` (`id_rol`, `nombre_rol`, `descripcion_rol`) VALUES
  (1, 'ADMIN', 'Administrador'),
  (2, 'USUARIO', 'Usuario normal');

-- El siguiente rol generado no debe reutilizar 1 ni 2.
ALTER TABLE `roles` AUTO_INCREMENT = 3;
