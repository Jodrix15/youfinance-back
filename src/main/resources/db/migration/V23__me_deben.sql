-- ============================================================================
-- Me deben: dinero del usuario que está en manos de otra persona, porque se lo
-- ha prestado o porque ha pagado por ella.
--
-- El saldo de las cuentas no cambia: el dinero ya salió con su movimiento. Lo
-- que cambia es qué parte de ese movimiento es gasto suyo, y que lo devuelto
-- deja de contar como ingreso.
-- ============================================================================

CREATE TABLE `prestamo` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` char(36) NOT NULL,
  `quien` varchar(80) NOT NULL,
  `motivo` varchar(255) DEFAULT NULL,
  `importe` decimal(38,2) NOT NULL,
  `fecha` date NOT NULL,
  -- Cuándo piensa devolverlo, si se sabe.
  `prevista` date DEFAULT NULL,
  -- Desde ese día lo que faltaba ya no se espera: pasa a ser gasto del usuario.
  `perdido_el` date DEFAULT NULL,
  -- Gasto con el que salió. Null si no está apuntado. Un gasto puede repartirse
  -- entre varias personas.
  `transaccion_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_prestamo_user` (`user_id`),
  KEY `idx_prestamo_transaccion` (`transaccion_id`),
  CONSTRAINT `fk_prestamo_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_prestamo_transaccion` FOREIGN KEY (`transaccion_id`) REFERENCES `transaccion` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Ingreso con el que se devuelve un préstamo, entero o una parte. El importe no
-- se repite aquí: es el del movimiento.
CREATE TABLE `prestamo_cobro` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `prestamo_id` bigint NOT NULL,
  `transaccion_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_prestamo_cobro_transaccion` (`transaccion_id`),
  KEY `idx_prestamo_cobro_prestamo` (`prestamo_id`),
  CONSTRAINT `fk_prestamo_cobro_prestamo` FOREIGN KEY (`prestamo_id`) REFERENCES `prestamo` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_prestamo_cobro_transaccion` FOREIGN KEY (`transaccion_id`) REFERENCES `transaccion` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
