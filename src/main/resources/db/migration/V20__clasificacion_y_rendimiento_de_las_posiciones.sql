-- ============================================================================
-- Divisa, zona y sector de cada posición, y lo necesario para calcular cuánto
-- rinden las inversiones.
--
-- No cambia ni borra ningún importe. La divisa, la zona y el sector quedan sin
-- indicar en lo que ya existe.
-- ============================================================================

ALTER TABLE `inversion`
  -- En qué divisa está lo que hay dentro. Solo para el reparto: los importes no se convierten.
  ADD COLUMN `divisa` varchar(4) DEFAULT NULL;

-- Qué porcentaje de la posición va a cada zona. Lo que falte hasta 100 está sin indicar.
CREATE TABLE `inversion_zona` (
  `inversion_id` bigint NOT NULL,
  `zona` varchar(20) NOT NULL,
  `porcentaje` decimal(5,2) NOT NULL,
  PRIMARY KEY (`inversion_id`,`zona`),
  CONSTRAINT `fk_inversion_zona_inversion` FOREIGN KEY (`inversion_id`) REFERENCES `inversion` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `inversion_sector` (
  `inversion_id` bigint NOT NULL,
  `sector` varchar(20) NOT NULL,
  `porcentaje` decimal(5,2) NOT NULL,
  PRIMARY KEY (`inversion_id`,`sector`),
  CONSTRAINT `fk_inversion_sector_inversion` FOREIGN KEY (`inversion_id`) REFERENCES `inversion` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Todo lo que cambia el valor de las posiciones de una cuenta sin ser ganancia ni
-- pérdida: compras, ventas, altas de algo que ya se tenía, bajas y cambios de cuenta.
-- Lo que `inversion_valor` suba o baje aparte de esto es lo que han rendido.
CREATE TABLE `inversion_flujo` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` char(36) NOT NULL,
  -- NULL = posiciones sin cuenta. Se va con la cuenta, igual que `inversion_valor`.
  `cuenta_id` bigint DEFAULT NULL,
  `fecha` date NOT NULL,
  -- Positivo si entra; negativo si sale.
  `importe` decimal(38,2) NOT NULL,
  -- La compra o venta que lo causó, si la hubo.
  `operacion_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_inversion_flujo_operacion` (`operacion_id`),
  KEY `idx_inversion_flujo_user` (`user_id`,`fecha`),
  CONSTRAINT `fk_inversion_flujo_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_inversion_flujo_cuenta` FOREIGN KEY (`cuenta_id`) REFERENCES `cuenta` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_inversion_flujo_operacion` FOREIGN KEY (`operacion_id`) REFERENCES `inversion_operacion` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Desde qué día se sabe todo lo anterior. En los usuarios que ya existen, hoy: de
-- antes no se sabe cuándo se aportó cada cantidad. NULL = desde su primera posición.
ALTER TABLE `users`
  ADD COLUMN `rendimiento_desde` date DEFAULT NULL;
UPDATE `users` SET `rendimiento_desde` = CURDATE();
