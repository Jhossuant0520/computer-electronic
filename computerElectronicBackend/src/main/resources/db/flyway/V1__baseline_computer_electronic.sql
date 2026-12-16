-- Computer & Electronic — V1 baseline de instalación nueva
-- Derivado exclusivamente del candidato F2 (computer_electronic_baseline_candidate.sql).
-- Motor de referencia: MariaDB 10.4.32. InnoDB. utf8mb4 / utf8mb4_general_ci.
-- 33 tablas. Sin datos operativos. Sin usuarios ni permisos del servidor.
--
-- La base destino debe existir vacía, creada aparte de esta migración:
--   CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci
--
-- FOREIGN_KEY_CHECKS permanece en 0 durante los CREATE porque el orden
-- alfabético incluye referencias hacia adelante. Las 40 claves foráneas
-- se conservan. Se reactiva al terminar.

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `ajustes_costo_producto` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `costo_anterior` decimal(14,2) DEFAULT NULL,
  `costo_nuevo` decimal(14,2) NOT NULL,
  `costo_producto_resultante` decimal(14,2) DEFAULT NULL,
  `fecha` datetime(6) NOT NULL,
  `motivo` enum('ACTUALIZACION_PROVEEDOR','CARGA_DE_COSTO_INICIAL','CORRECCION_ERROR','OTRO','REVALUACION') NOT NULL,
  `observaciones` varchar(500) DEFAULT NULL,
  `stock_al_ajustar` int(11) NOT NULL,
  `usuario_registro` varchar(100) DEFAULT NULL,
  `producto_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKjprunrm6tfv0xumi4bir0arqo` (`producto_id`),
  CONSTRAINT `FKjprunrm6tfv0xumi4bir0arqo` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `categorias_producto` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `codigo` varchar(40) NOT NULL,
  `fecha_creacion` timestamp NOT NULL DEFAULT current_timestamp(),
  `nombre` varchar(100) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKj1gbeybniqu4fqvoccdt7y3ba` (`codigo`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `clientes` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `email` varchar(150) DEFAULT NULL,
  `fecha_registro` datetime(6) NOT NULL,
  `nombre` varchar(150) NOT NULL,
  `notas` varchar(500) DEFAULT NULL,
  `numero_documento` varchar(40) DEFAULT NULL,
  `telefono` varchar(40) DEFAULT NULL,
  `tipo_cliente` enum('CONSUMIDOR_FINAL','EMPRESA','PERSONA') NOT NULL,
  `tipo_documento` enum('CC','CE','NINGUNO','NIT','PASAPORTE') DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_clientes_documento` (`tipo_documento`,`numero_documento`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `compras` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `created_by` varchar(100) DEFAULT NULL,
  `descuento` decimal(14,2) NOT NULL,
  `estado` enum('CANCELADA','COMPLETADA','DEVUELTA','PARCIALMENTE_DEVUELTA','PENDIENTE') NOT NULL,
  `fecha` datetime(6) NOT NULL,
  `fecha_anulada` datetime(6) DEFAULT NULL,
  `fecha_completada` datetime(6) DEFAULT NULL,
  `numero` varchar(30) NOT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `subtotal` decimal(14,2) NOT NULL,
  `total` decimal(14,2) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `proveedor_id` bigint(20) NOT NULL,
  `proveedor_documento_snapshot` varchar(40) DEFAULT NULL,
  `proveedor_nombre_snapshot` varchar(150) DEFAULT NULL,
  `condicion_pago_aplicada` enum('CONTADO','CREDITO') DEFAULT NULL,
  `contacto_nombre_snapshot` varchar(150) DEFAULT NULL,
  `contacto_proveedor_id` bigint(20) DEFAULT NULL,
  `dias_credito_aplicados` int(11) DEFAULT NULL,
  `fecha_documento_proveedor` datetime(6) DEFAULT NULL,
  `fecha_entrega` datetime(6) DEFAULT NULL,
  `fecha_vencimiento` datetime(6) DEFAULT NULL,
  `impuesto_total` decimal(14,2) NOT NULL,
  `moneda` varchar(3) NOT NULL,
  `numero_cotizacion_proveedor` varchar(80) DEFAULT NULL,
  `numero_documento_externo` varchar(80) DEFAULT NULL,
  `numero_orden_compra` varchar(80) DEFAULT NULL,
  `tipo_documento_externo` enum('FACTURA','OTRO','PEDIDO') DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKoq3efyq28hy9h7jr39mgok834` (`numero`),
  KEY `FKabfd3b61ss0f7ebhao6evn5ec` (`proveedor_id`),
  KEY `idx_compras_num_doc_ext` (`numero_documento_externo`),
  CONSTRAINT `FKabfd3b61ss0f7ebhao6evn5ec` FOREIGN KEY (`proveedor_id`) REFERENCES `proveedores` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `contactos_proveedor` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `cargo` varchar(100) DEFAULT NULL,
  `celular` varchar(40) DEFAULT NULL,
  `email` varchar(150) DEFAULT NULL,
  `fecha_actualizacion` datetime(6) DEFAULT NULL,
  `fecha_registro` datetime(6) NOT NULL,
  `nombre` varchar(150) NOT NULL,
  `principal` bit(1) NOT NULL,
  `telefono` varchar(40) DEFAULT NULL,
  `tipo_contacto` enum('COMERCIAL','FACTURACION','LOGISTICA','OTRO','SOPORTE') NOT NULL,
  `proveedor_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_contactos_proveedor` (`proveedor_id`),
  KEY `idx_contactos_proveedor_activo` (`proveedor_id`,`activo`),
  CONSTRAINT `FKp30uafxuwd91emmh6r7dstmj1` FOREIGN KEY (`proveedor_id`) REFERENCES `proveedores` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `cotizaciones_comerciales` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cliente_nombre_snapshot` varchar(150) NOT NULL,
  `estado` enum('ANULADA','APROBADA','BORRADOR','PENDIENTE_APROBACION','RECHAZADA') NOT NULL,
  `fecha` datetime(6) NOT NULL,
  `fecha_actualizacion` datetime(6) DEFAULT NULL,
  `fecha_anulacion` datetime(6) DEFAULT NULL,
  `fecha_aprobacion` datetime(6) DEFAULT NULL,
  `fecha_presentacion` datetime(6) DEFAULT NULL,
  `fecha_rechazo` datetime(6) DEFAULT NULL,
  `motivo_rechazo` varchar(1000) DEFAULT NULL,
  `numero` varchar(30) NOT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `subtotal` decimal(14,2) NOT NULL,
  `token_consulta` varchar(64) NOT NULL,
  `total` decimal(14,2) NOT NULL,
  `usuario_anulacion` varchar(100) DEFAULT NULL,
  `usuario_aprobacion` varchar(100) DEFAULT NULL,
  `usuario_creacion` varchar(100) NOT NULL,
  `usuario_presentacion` varchar(100) DEFAULT NULL,
  `usuario_rechazo` varchar(100) DEFAULT NULL,
  `cliente_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKqgmdbgjughwhah7sfsrj56nv0` (`numero`),
  UNIQUE KEY `UK7fy73nkk12px1woadiycmal2q` (`token_consulta`),
  KEY `FKgaetkc0rd5ogc58rdmx48rqs7` (`cliente_id`),
  CONSTRAINT `FKgaetkc0rd5ogc58rdmx48rqs7` FOREIGN KEY (`cliente_id`) REFERENCES `clientes` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `cotizaciones_servicio` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `estado` enum('ANULADA','APROBADA','BORRADOR','PENDIENTE_APROBACION','RECHAZADA') NOT NULL,
  `fecha_aprobacion` datetime(6) DEFAULT NULL,
  `fecha_creacion` datetime(6) NOT NULL,
  `fecha_presentacion` datetime(6) DEFAULT NULL,
  `fecha_rechazo` datetime(6) DEFAULT NULL,
  `motivo_ampliacion` varchar(500) DEFAULT NULL,
  `numero` varchar(30) NOT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `subtotal` decimal(14,2) NOT NULL,
  `tipo` enum('ADICIONAL','INICIAL') NOT NULL,
  `total` decimal(14,2) NOT NULL,
  `usuario_aprobacion` varchar(100) DEFAULT NULL,
  `usuario_creacion` varchar(100) NOT NULL,
  `usuario_presentacion` varchar(100) DEFAULT NULL,
  `usuario_rechazo` varchar(100) DEFAULT NULL,
  `orden_servicio_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKfm4i4u7lubi5wvyw2usieofht` (`numero`),
  KEY `FKk0qgjvopncyakeygg69gs8r71` (`orden_servicio_id`),
  CONSTRAINT `FKk0qgjvopncyakeygg69gs8r71` FOREIGN KEY (`orden_servicio_id`) REFERENCES `ordenes_servicio` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `cuentas_por_pagar` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `compra_numero` varchar(30) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `created_by` varchar(100) DEFAULT NULL,
  `estado` enum('ANULADA','PAGADA','PARCIALMENTE_PAGADA','PENDIENTE') NOT NULL,
  `fecha_vencimiento` datetime(6) DEFAULT NULL,
  `moneda` varchar(3) NOT NULL,
  `proveedor_nombre` varchar(150) NOT NULL,
  `saldo_inicial` decimal(14,2) NOT NULL,
  `saldo_pendiente` decimal(14,2) NOT NULL,
  `total_devoluciones` decimal(14,2) NOT NULL,
  `total_pagado` decimal(14,2) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `compra_id` bigint(20) NOT NULL,
  `proveedor_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK6l4fr7do200cjylhyocw6ycu5` (`compra_id`),
  KEY `FKt0pfuhjs75l238afgi3osoal2` (`proveedor_id`),
  CONSTRAINT `FKqybtku64kesmy3md6789pqxnc` FOREIGN KEY (`compra_id`) REFERENCES `compras` (`id`),
  CONSTRAINT `FKt0pfuhjs75l238afgi3osoal2` FOREIGN KEY (`proveedor_id`) REFERENCES `proveedores` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `detalle_compra` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cantidad` int(11) NOT NULL,
  `cantidad_devuelta` int(11) NOT NULL,
  `categoria_codigo` varchar(40) DEFAULT NULL,
  `costo_unitario` decimal(14,2) NOT NULL,
  `producto_nombre` varchar(150) NOT NULL,
  `subtotal` decimal(14,2) NOT NULL,
  `compra_id` bigint(20) NOT NULL,
  `producto_id` bigint(20) NOT NULL,
  `porcentaje_impuesto` decimal(7,2) NOT NULL,
  `referencia_proveedor` varchar(80) DEFAULT NULL,
  `valor_impuesto` decimal(14,2) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKh4rhi4dqyjuo23ir3yxmqu031` (`compra_id`),
  KEY `FK8b0jvrk3kn8aq74xxjjhjoy95` (`producto_id`),
  CONSTRAINT `FK8b0jvrk3kn8aq74xxjjhjoy95` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`),
  CONSTRAINT `FKh4rhi4dqyjuo23ir3yxmqu031` FOREIGN KEY (`compra_id`) REFERENCES `compras` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `detalle_devolucion_compra` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cantidad` int(11) NOT NULL,
  `costo_conocido` bit(1) NOT NULL,
  `costo_unitario` decimal(14,2) DEFAULT NULL,
  `monto_devuelto` decimal(14,2) NOT NULL,
  `detalle_compra_id` bigint(20) NOT NULL,
  `devolucion_id` bigint(20) NOT NULL,
  `producto_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK44dxxfufhj4lfkrtsrsa64usn` (`detalle_compra_id`),
  KEY `FKr1q5qydwt54hl0474o926tvq` (`devolucion_id`),
  KEY `FKk0kqsgumfwnd1gu4y57txfttp` (`producto_id`),
  CONSTRAINT `FK44dxxfufhj4lfkrtsrsa64usn` FOREIGN KEY (`detalle_compra_id`) REFERENCES `detalle_compra` (`id`),
  CONSTRAINT `FKk0kqsgumfwnd1gu4y57txfttp` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`),
  CONSTRAINT `FKr1q5qydwt54hl0474o926tvq` FOREIGN KEY (`devolucion_id`) REFERENCES `devoluciones_compra` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `detalle_devolucion_venta` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cantidad` int(11) NOT NULL,
  `costo_conocido` bit(1) NOT NULL,
  `costo_unitario` decimal(14,2) DEFAULT NULL,
  `monto_devuelto` decimal(14,2) NOT NULL,
  `detalle_venta_id` bigint(20) NOT NULL,
  `devolucion_id` bigint(20) NOT NULL,
  `producto_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK2y0hmiw0660xc1dtmie6b4nnt` (`detalle_venta_id`),
  KEY `FKblm7tll1x0xvqdvhy5nn2lym2` (`devolucion_id`),
  KEY `FK3ths2u46v3lhk43e0wajkqie9` (`producto_id`),
  CONSTRAINT `FK2y0hmiw0660xc1dtmie6b4nnt` FOREIGN KEY (`detalle_venta_id`) REFERENCES `detalle_venta` (`id`),
  CONSTRAINT `FK3ths2u46v3lhk43e0wajkqie9` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`),
  CONSTRAINT `FKblm7tll1x0xvqdvhy5nn2lym2` FOREIGN KEY (`devolucion_id`) REFERENCES `devoluciones_venta` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `detalle_venta` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cantidad` int(11) NOT NULL,
  `cantidad_devuelta` int(11) NOT NULL,
  `categoria_codigo` varchar(40) DEFAULT NULL,
  `costo_conocido` bit(1) NOT NULL,
  `costo_unitario` decimal(14,2) DEFAULT NULL,
  `descuento_linea` decimal(14,2) NOT NULL,
  `precio_unitario` decimal(14,2) NOT NULL,
  `producto_nombre` varchar(150) NOT NULL,
  `subtotal` decimal(14,2) NOT NULL,
  `producto_id` bigint(20) NOT NULL,
  `venta_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKdn5t1y68ckfy82hqxs0lmi9e` (`producto_id`),
  KEY `FK834rjd9cwo349m5xdf1knbl0l` (`venta_id`),
  CONSTRAINT `FK834rjd9cwo349m5xdf1knbl0l` FOREIGN KEY (`venta_id`) REFERENCES `ventas` (`id`),
  CONSTRAINT `FKdn5t1y68ckfy82hqxs0lmi9e` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `detalles_cotizacion_comercial` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cantidad` decimal(14,2) NOT NULL,
  `descripcion` varchar(255) NOT NULL,
  `precio_unitario` decimal(14,2) NOT NULL,
  `producto_nombre_snapshot` varchar(150) DEFAULT NULL,
  `subtotal` decimal(14,2) NOT NULL,
  `tipo` enum('MANO_OBRA','OTRO','PRODUCTO') NOT NULL,
  `cotizacion_id` bigint(20) NOT NULL,
  `producto_id` bigint(20) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK838gtoy0eqyemf4j4kjp1qe3s` (`cotizacion_id`),
  KEY `FK226o8jsorq9nm9yhplrk10em9` (`producto_id`),
  CONSTRAINT `FK226o8jsorq9nm9yhplrk10em9` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`),
  CONSTRAINT `FK838gtoy0eqyemf4j4kjp1qe3s` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones_comerciales` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `detalles_cotizacion_servicio` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cantidad` decimal(14,2) NOT NULL,
  `descripcion` varchar(255) NOT NULL,
  `precio_unitario` decimal(14,2) NOT NULL,
  `producto_nombre_snapshot` varchar(150) DEFAULT NULL,
  `subtotal` decimal(14,2) NOT NULL,
  `tipo` enum('MANO_OBRA','OTRO','REPUESTO') NOT NULL,
  `cotizacion_id` bigint(20) NOT NULL,
  `orden_servicio_repuesto_id` bigint(20) DEFAULT NULL,
  `producto_id` bigint(20) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKjwk3r5lfju29fqmqomg128una` (`cotizacion_id`),
  KEY `FKk592ijusa3pidsdqi0xyn0105` (`orden_servicio_repuesto_id`),
  KEY `FKb3xv9i6d8ks1t9kwffhc1gipm` (`producto_id`),
  CONSTRAINT `FKb3xv9i6d8ks1t9kwffhc1gipm` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`),
  CONSTRAINT `FKjwk3r5lfju29fqmqomg128una` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones_servicio` (`id`),
  CONSTRAINT `FKk592ijusa3pidsdqi0xyn0105` FOREIGN KEY (`orden_servicio_repuesto_id`) REFERENCES `orden_servicio_repuestos` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `devoluciones_compra` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `costo_completo_conocido` bit(1) NOT NULL,
  `costo_total_devuelto` decimal(14,2) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `created_by` varchar(100) DEFAULT NULL,
  `estado` enum('REEMBOLSADA','REGISTRADA') NOT NULL,
  `fecha` datetime(6) NOT NULL,
  `fecha_reembolso` datetime(6) DEFAULT NULL,
  `metodo_reembolso` enum('CAMBIO_PRODUCTO','EFECTIVO','NOTA_CREDITO','TARJETA','TRANSFERENCIA') DEFAULT NULL,
  `monto_total_devuelto` decimal(14,2) NOT NULL,
  `motivo` enum('ERROR_EN_COMPRA','EXCESO_DE_PEDIDO','GARANTIA','OTRO','PRODUCTO_DEFECTUOSO','PRODUCTO_INCORRECTO','PRODUCTO_VENCIDO') NOT NULL,
  `numero` varchar(30) NOT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `compra_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK38koj9wnabdoecbyqronpavei` (`numero`),
  KEY `FKsep5hxwqvlfxd9kbqqunm458j` (`compra_id`),
  CONSTRAINT `FKsep5hxwqvlfxd9kbqqunm458j` FOREIGN KEY (`compra_id`) REFERENCES `compras` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `devoluciones_venta` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `costo_completo_conocido` bit(1) NOT NULL,
  `costo_total_devuelto` decimal(14,2) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `created_by` varchar(100) DEFAULT NULL,
  `estado` enum('REEMBOLSADA','REGISTRADA') NOT NULL,
  `fecha` datetime(6) NOT NULL,
  `fecha_reembolso` datetime(6) DEFAULT NULL,
  `metodo_reembolso` enum('CAMBIO_PRODUCTO','EFECTIVO','NOTA_CREDITO','TARJETA','TRANSFERENCIA') DEFAULT NULL,
  `monto_total_devuelto` decimal(14,2) NOT NULL,
  `motivo` enum('ERROR_EN_VENTA','GARANTIA','INSATISFACCION_CLIENTE','OTRO','PRODUCTO_DEFECTUOSO','PRODUCTO_INCORRECTO') NOT NULL,
  `numero` varchar(30) NOT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `venta_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKgu9spmu2u44own9ofp4fprus` (`numero`),
  KEY `FK9nkbq5cecs82m0844la0n1r6p` (`venta_id`),
  CONSTRAINT `FK9nkbq5cecs82m0844la0n1r6p` FOREIGN KEY (`venta_id`) REFERENCES `ventas` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `documentos_cotizacion_comercial` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `fecha_generacion` datetime(6) NOT NULL,
  `hash_sha256` varchar(64) DEFAULT NULL,
  `nombre_archivo` varchar(180) NOT NULL,
  `storage_key` varchar(120) NOT NULL,
  `usuario_generacion` varchar(100) NOT NULL,
  `version` int(11) NOT NULL,
  `cotizacion_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK2fumk0bsvtpv68p4ls6savrew` (`storage_key`),
  KEY `FK36xpxejh493mqf00o4gia75ff` (`cotizacion_id`),
  CONSTRAINT `FK36xpxejh493mqf00o4gia75ff` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones_comerciales` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `documentos_orden_servicio` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `fecha_generacion` datetime(6) NOT NULL,
  `hash_sha256` varchar(64) DEFAULT NULL,
  `nombre_archivo` varchar(180) NOT NULL,
  `storage_key` varchar(120) NOT NULL,
  `tipo_documento` enum('ACTA_ENTREGA','COMPROBANTE_RECEPCION','COTIZACION') NOT NULL,
  `token_documento` varchar(64) DEFAULT NULL,
  `usuario_generacion` varchar(100) NOT NULL,
  `version` int(11) NOT NULL,
  `cotizacion_id` bigint(20) DEFAULT NULL,
  `orden_servicio_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKrm0m4ru22fpcpxaj3fkhw5vbu` (`storage_key`),
  UNIQUE KEY `UKkp9ma53wli73tyqxb2dcnpiya` (`token_documento`),
  KEY `FKmpkm8p6tcdldlhmhk9djvhxfk` (`cotizacion_id`),
  KEY `FKkgsfrno7o9615x76502ars4ls` (`orden_servicio_id`),
  CONSTRAINT `FKkgsfrno7o9615x76502ars4ls` FOREIGN KEY (`orden_servicio_id`) REFERENCES `ordenes_servicio` (`id`),
  CONSTRAINT `FKmpkm8p6tcdldlhmhk9djvhxfk` FOREIGN KEY (`cotizacion_id`) REFERENCES `cotizaciones_servicio` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `entregas_orden_servicio` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cliente_confirmo` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `documento_cliente` varchar(50) DEFAULT NULL,
  `fecha_entrega` datetime(6) NOT NULL,
  `firma_url` varchar(500) DEFAULT NULL,
  `nombre_cliente` varchar(150) DEFAULT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `usuario_responsable` varchar(100) NOT NULL,
  `orden_servicio_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK7ahmlernnagiirtrjpu7pldi0` (`orden_servicio_id`),
  CONSTRAINT `FK6f61pu9y5fpwbbx89155y0nd9` FOREIGN KEY (`orden_servicio_id`) REFERENCES `ordenes_servicio` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `equipos` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `fecha_registro` datetime(6) NOT NULL,
  `marca` varchar(80) DEFAULT NULL,
  `modelo` varchar(80) DEFAULT NULL,
  `nombre` varchar(120) DEFAULT NULL,
  `numero_serie` varchar(100) DEFAULT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `tipo_equipo` enum('CELULAR','COMPUTADOR','IMPRESORA','MONITOR','OTRO','PORTATIL','SERVIDOR') NOT NULL,
  `cliente_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK6tbh76v8b23ywgtdb51kxo1rl` (`cliente_id`),
  CONSTRAINT `FK6tbh76v8b23ywgtdb51kxo1rl` FOREIGN KEY (`cliente_id`) REFERENCES `clientes` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `historial_estado_orden_servicio` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `estado_anterior` enum('APROBADO','CANCELADO','CERRADO','COTIZADO','DIAGNOSTICADO','ENTREGADO','EN_DIAGNOSTICO','EN_REPARACION','ESPERA_REPUESTO','LISTO','PENDIENTE_APROBACION','RECEPCIONADO','REQUIERE_APROBACION_ADICIONAL') NOT NULL,
  `estado_nuevo` enum('APROBADO','CANCELADO','CERRADO','COTIZADO','DIAGNOSTICADO','ENTREGADO','EN_DIAGNOSTICO','EN_REPARACION','ESPERA_REPUESTO','LISTO','PENDIENTE_APROBACION','RECEPCIONADO','REQUIERE_APROBACION_ADICIONAL') NOT NULL,
  `fecha_cambio` datetime(6) NOT NULL,
  `motivo` varchar(500) NOT NULL,
  `observacion` varchar(1000) DEFAULT NULL,
  `usuario` varchar(100) NOT NULL,
  `orden_servicio_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK6tn7fgf5ao5crogxwxr7jcy4h` (`orden_servicio_id`),
  CONSTRAINT `FK6tn7fgf5ao5crogxwxr7jcy4h` FOREIGN KEY (`orden_servicio_id`) REFERENCES `ordenes_servicio` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `movimientos_inventario` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cantidad` int(11) NOT NULL,
  `costo_producto_resultante` decimal(14,2) DEFAULT NULL,
  `costo_unitario` decimal(14,2) DEFAULT NULL,
  `direccion` enum('ENTRADA','SALIDA') NOT NULL,
  `fecha` datetime(6) NOT NULL,
  `observaciones` varchar(500) DEFAULT NULL,
  `referencia_id` bigint(20) DEFAULT NULL,
  `referencia_tipo` enum('AJUSTE_MANUAL','CARGA_INICIAL','COMPRA','DEVOLUCION_COMPRA','DEVOLUCION_VENTA','ORDEN_SERVICIO','VENTA') NOT NULL,
  `stock_anterior` int(11) NOT NULL,
  `stock_nuevo` int(11) NOT NULL,
  `tipo` enum('AJUSTE_ENTRADA','AJUSTE_SALIDA','CARGA_INICIAL','COMPRA','CONSUMO_SERVICIO','DEVOLUCION_COMPRA','DEVOLUCION_SERVICIO','DEVOLUCION_VENTA','MERMA','VENTA') NOT NULL,
  `usuario_registro` varchar(100) DEFAULT NULL,
  `producto_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK36oqksnam23hjdna6ny4oimsm` (`producto_id`),
  CONSTRAINT `FK36oqksnam23hjdna6ny4oimsm` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `notificaciones` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `asunto` varchar(255) DEFAULT NULL,
  `canal` enum('EMAIL','WHATSAPP') NOT NULL,
  `cliente_id` bigint(20) DEFAULT NULL,
  `cotizacion_id` bigint(20) DEFAULT NULL,
  `cuerpo_renderizado` text DEFAULT NULL,
  `destinatario_ref` varchar(120) DEFAULT NULL,
  `error_resumen` varchar(500) DEFAULT NULL,
  `estado` enum('CANCELADA','ENVIADA','FALLIDA','PENDIENTE','PROCESANDO') NOT NULL,
  `fecha_actualizacion` datetime(6) NOT NULL,
  `fecha_creacion` datetime(6) NOT NULL,
  `fecha_envio` datetime(6) DEFAULT NULL,
  `idempotency_key` varchar(160) NOT NULL,
  `orden_servicio_id` bigint(20) DEFAULT NULL,
  `plantilla_codigo` varchar(80) NOT NULL,
  `tipo_evento` enum('COTIZACION_ADICIONAL_DISPONIBLE','COTIZACION_DISPONIBLE','DIAGNOSTICO_COMPLETADO','EQUIPO_ENTREGADO','EQUIPO_LISTO','ORDEN_RECIBIDA') NOT NULL,
  `url_consulta_publica` varchar(500) DEFAULT NULL,
  `adapter_codigo` varchar(80) DEFAULT NULL,
  `proveedor_mensaje_id` varchar(120) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_notificaciones_idempotency` (`idempotency_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `orden_servicio_repuestos` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `anulado` bit(1) NOT NULL,
  `cantidad_consumida` int(11) NOT NULL,
  `cantidad_devuelta` int(11) NOT NULL,
  `cantidad_planificada` int(11) NOT NULL,
  `costo_conocido` bit(1) NOT NULL,
  `costo_unitario` decimal(14,2) DEFAULT NULL,
  `fecha_registro` datetime(6) NOT NULL,
  `fecha_ultima_devolucion` datetime(6) DEFAULT NULL,
  `fecha_ultimo_consumo` datetime(6) DEFAULT NULL,
  `producto_nombre` varchar(150) NOT NULL,
  `orden_servicio_id` bigint(20) NOT NULL,
  `producto_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKmpt1yb67ou2cs47u8havjxwqf` (`orden_servicio_id`),
  KEY `FKh05peoojgu193dpwuf08hw6bp` (`producto_id`),
  CONSTRAINT `FKh05peoojgu193dpwuf08hw6bp` FOREIGN KEY (`producto_id`) REFERENCES `productos` (`id`),
  CONSTRAINT `FKmpt1yb67ou2cs47u8havjxwqf` FOREIGN KEY (`orden_servicio_id`) REFERENCES `ordenes_servicio` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `ordenes_servicio` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `created_by` varchar(100) DEFAULT NULL,
  `diagnostico` varchar(2000) DEFAULT NULL,
  `estado` enum('APROBADO','CANCELADO','CERRADO','COTIZADO','DIAGNOSTICADO','ENTREGADO','EN_DIAGNOSTICO','EN_REPARACION','ESPERA_REPUESTO','LISTO','PENDIENTE_APROBACION','RECEPCIONADO','REQUIERE_APROBACION_ADICIONAL') NOT NULL,
  `fecha_actualizacion` datetime(6) NOT NULL,
  `fecha_cierre` datetime(6) DEFAULT NULL,
  `fecha_recepcion` datetime(6) NOT NULL,
  `numero` varchar(30) NOT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `problema_reportado` varchar(2000) DEFAULT NULL,
  `trabajo_realizado` varchar(2000) DEFAULT NULL,
  `cliente_id` bigint(20) NOT NULL,
  `equipo_id` bigint(20) NOT NULL,
  `token_consulta` varchar(64) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK2nqo4k7qe92napcgwrb53pyv6` (`numero`),
  KEY `FKhdu0oyrnb1e7vtxfpybybf9c9` (`cliente_id`),
  KEY `FKq97apwlpy6pt2pv2nleh2rjct` (`equipo_id`),
  CONSTRAINT `FKhdu0oyrnb1e7vtxfpybybf9c9` FOREIGN KEY (`cliente_id`) REFERENCES `clientes` (`id`),
  CONSTRAINT `FKq97apwlpy6pt2pv2nleh2rjct` FOREIGN KEY (`equipo_id`) REFERENCES `equipos` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `pagos_cxp` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `anulado_at` datetime(6) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `created_by` varchar(100) DEFAULT NULL,
  `fecha` datetime(6) NOT NULL,
  `metodo_pago` enum('EFECTIVO','OTRO','TARJETA','TRANSFERENCIA') NOT NULL,
  `observacion` varchar(1000) DEFAULT NULL,
  `referencia` varchar(120) DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `valor` decimal(14,2) NOT NULL,
  `cuenta_por_pagar_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK5clrm281ivr0w6nlkjp2lv3ar` (`cuenta_por_pagar_id`),
  CONSTRAINT `FK5clrm281ivr0w6nlkjp2lv3ar` FOREIGN KEY (`cuenta_por_pagar_id`) REFERENCES `cuentas_por_pagar` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `productos` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `descripcion` varchar(2000) DEFAULT NULL,
  `fecha_actualizacion` datetime(6) DEFAULT NULL,
  `fecha_creacion` datetime(6) NOT NULL,
  `imagen_url` varchar(500) DEFAULT NULL,
  `marca` varchar(100) NOT NULL,
  `nombre` varchar(150) NOT NULL,
  `costo_actual` decimal(14,2) DEFAULT NULL,
  `precio_venta_actual` decimal(14,2) NOT NULL,
  `stock_actual` int(11) NOT NULL,
  `categoria_id` bigint(20) NOT NULL,
  `codigo_barras` varchar(50) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKb2vi4382tjm9b8q2sgfiox2ec` (`codigo_barras`),
  KEY `FKmqe997tmt8us0w4x6878jap0q` (`categoria_id`),
  CONSTRAINT `FKmqe997tmt8us0w4x6878jap0q` FOREIGN KEY (`categoria_id`) REFERENCES `categorias_producto` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `proveedores` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `contacto` varchar(150) DEFAULT NULL,
  `documento` varchar(40) DEFAULT NULL,
  `email` varchar(150) DEFAULT NULL,
  `fecha_registro` datetime(6) NOT NULL,
  `nombre` varchar(150) NOT NULL,
  `notas` varchar(500) DEFAULT NULL,
  `telefono` varchar(40) DEFAULT NULL,
  `ciudad` varchar(100) DEFAULT NULL,
  `condicion_pago` enum('CONTADO','CREDITO') DEFAULT NULL,
  `departamento` varchar(100) DEFAULT NULL,
  `dias_credito` int(11) DEFAULT NULL,
  `direccion` varchar(255) DEFAULT NULL,
  `fecha_actualizacion` datetime(6) DEFAULT NULL,
  `nombre_comercial` varchar(150) DEFAULT NULL,
  `telefono_alternativo` varchar(40) DEFAULT NULL,
  `tipo_documento` enum('CC','CE','NINGUNO','NIT','PASAPORTE') DEFAULT NULL,
  `web` varchar(200) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKffj6y49mpe4t7pj6klbksla0t` (`documento`),
  KEY `idx_proveedores_tipo_documento` (`tipo_documento`),
  KEY `idx_proveedores_ciudad` (`ciudad`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `recepciones_orden_servicio` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cliente_confirmo` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `documento_cliente` varchar(50) DEFAULT NULL,
  `fecha_recepcion` datetime(6) NOT NULL,
  `firma_url` varchar(500) DEFAULT NULL,
  `nombre_cliente` varchar(150) DEFAULT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `usuario_responsable` varchar(100) NOT NULL,
  `orden_servicio_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKafbr4hdkip5cko5g68prk8xfp` (`orden_servicio_id`),
  CONSTRAINT `FKqvndhww23br5l1ixy0savyul6` FOREIGN KEY (`orden_servicio_id`) REFERENCES `ordenes_servicio` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `roles` (
  `id_rol` int(11) NOT NULL AUTO_INCREMENT,
  `descripcion_rol` varchar(255) DEFAULT NULL,
  `nombre_rol` varchar(255) NOT NULL,
  PRIMARY KEY (`id_rol`),
  UNIQUE KEY `UK7odo9mpa3aq06bh7o6ri3v5ue` (`nombre_rol`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `secuencias_documento` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `anio` int(11) NOT NULL,
  `tipo` enum('COMPRA','COTIZACION_COMERCIAL','COTIZACION_SERVICIO','DEVOLUCION_COMPRA','DEVOLUCION_VENTA','ORDEN_SERVICIO','VENTA') NOT NULL,
  `ultimo_valor` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_secuencias_tipo_anio` (`tipo`,`anio`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `usuarios` (
  `id_usuario` int(11) NOT NULL AUTO_INCREMENT,
  `activo` bit(1) NOT NULL,
  `fecha_creacion` datetime(6) DEFAULT NULL,
  `username` varchar(255) NOT NULL,
  `password_hash` varchar(255) NOT NULL,
  `email` varchar(255) NOT NULL,
  `ultimo_login` datetime(6) DEFAULT NULL,
  `id_rol` int(11) NOT NULL,
  `email_verificado` tinyint(1) NOT NULL DEFAULT 0,
  `token_verificacion` varchar(255) DEFAULT NULL,
  `token_verificacion_expiracion` datetime DEFAULT NULL,
  `foto_url` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id_usuario`),
  UNIQUE KEY `UKm2dvbwfge291euvmk6vkkocao` (`username`),
  UNIQUE KEY `email` (`email`),
  KEY `FK3kl77pehgupicftwfreqnjkll` (`id_rol`),
  CONSTRAINT `FK3kl77pehgupicftwfreqnjkll` FOREIGN KEY (`id_rol`) REFERENCES `roles` (`id_rol`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE `ventas` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `created_by` varchar(100) DEFAULT NULL,
  `descuento` decimal(14,2) NOT NULL,
  `estado` enum('CANCELADA','COMPLETADA','DEVUELTA','PARCIALMENTE_DEVUELTA','PENDIENTE') NOT NULL,
  `fecha` datetime(6) NOT NULL,
  `fecha_anulada` datetime(6) DEFAULT NULL,
  `fecha_completada` datetime(6) DEFAULT NULL,
  `metodo_pago` enum('CREDITO','EFECTIVO','OTRO','TARJETA','TRANSFERENCIA') NOT NULL,
  `numero` varchar(30) NOT NULL,
  `observaciones` varchar(1000) DEFAULT NULL,
  `subtotal` decimal(14,2) NOT NULL,
  `total` decimal(14,2) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `cliente_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK1ud2qhwp9bdpk3feb9hoop0jj` (`numero`),
  KEY `FK4dgjhccl2uuo8swmxlxb4ipb5` (`cliente_id`),
  CONSTRAINT `FK4dgjhccl2uuo8swmxlxb4ipb5` FOREIGN KEY (`cliente_id`) REFERENCES `clientes` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;


SET FOREIGN_KEY_CHECKS = 1;
