-- ============================================================================
-- Huchas: dinero apartado dentro de una cuenta para algo concreto.
--
-- El saldo de la cuenta no cambia: sigue siendo su saldo inicial más sus
-- movimientos. Una hucha solo dice qué parte de ese saldo ya tiene destino.
-- ============================================================================

CREATE TABLE `hucha` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` char(36) NOT NULL,
  `cuenta_id` bigint NOT NULL,
  `nombre` varchar(80) NOT NULL,
  -- Dibujo elegido. El color sale de él.
  `imagen` varchar(20) NOT NULL,
  `meta` decimal(38,2) DEFAULT NULL,
  -- Siempre el día 1: se elige mes y año.
  `fecha_meta` date DEFAULT NULL,
  `aportacion_mes` decimal(38,2) DEFAULT NULL,
  -- 1 = gastar de ella baja lo avanzado (un fondo de emergencia que se rellena).
  `baja_al_gastar` bit(1) NOT NULL DEFAULT b'0',
  -- 1 = la hucha es el saldo entero de la cuenta, que no puede tener otras.
  `toda_la_cuenta` bit(1) NOT NULL DEFAULT b'0',
  `orden` int NOT NULL DEFAULT 0,
  `archivada_el` date DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_hucha_user` (`user_id`),
  KEY `idx_hucha_cuenta` (`cuenta_id`),
  CONSTRAINT `fk_hucha_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_hucha_cuenta` FOREIGN KEY (`cuenta_id`) REFERENCES `cuenta` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Dinero que entra (positivo) o sale (negativo) de una hucha sin salir de la
-- cuenta. No es un movimiento de la cuenta: por eso no está en `transaccion`.
CREATE TABLE `hucha_movimiento` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `hucha_id` bigint NOT NULL,
  `fecha` date NOT NULL,
  `importe` decimal(38,2) NOT NULL,
  -- INICIAL, ASIGNADO, IMPORTADO o ARCHIVO.
  `origen` varchar(12) NOT NULL,
  `descripcion` varchar(255) DEFAULT NULL,
  `en_presupuesto` bit(1) NOT NULL DEFAULT b'0',
  -- Compartido por los dos lados cuando pasa de una hucha a otra.
  `traspaso_id` char(36) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_hucha_movimiento_hucha` (`hucha_id`,`fecha`),
  KEY `idx_hucha_movimiento_traspaso` (`traspaso_id`),
  CONSTRAINT `fk_hucha_movimiento_hucha` FOREIGN KEY (`hucha_id`) REFERENCES `hucha` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Hucha con la que se paga un gasto. Al borrar la hucha, el gasto sigue y pasa a
-- salir de lo libre.
ALTER TABLE `transaccion`
  ADD COLUMN `hucha_id` bigint DEFAULT NULL,
  ADD KEY `idx_transaccion_hucha` (`hucha_id`),
  ADD CONSTRAINT `fk_transaccion_hucha` FOREIGN KEY (`hucha_id`) REFERENCES `hucha` (`id`) ON DELETE SET NULL;

-- 0 = su dinero no se ofrece ni se suma como disponible para huchas.
ALTER TABLE `cuenta`
  ADD COLUMN `para_huchas` bit(1) NOT NULL DEFAULT b'1';
