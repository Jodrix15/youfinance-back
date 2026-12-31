-- ============================================================================
-- Cantidad y precio de cada posición, para que su valor salga de cantidad × precio.
--
-- Todo queda vacío en lo que ya existe: cada posición sigue con el valor que
-- tenía hasta que se complete. No se cambia ni se borra ningún importe.
-- ============================================================================

ALTER TABLE `inversion`
  -- ISIN o símbolo (IE00…, BTC). Solo informativo: ningún precio llega solo.
  ADD COLUMN `codigo` varchar(20) DEFAULT NULL,
  ADD COLUMN `cantidad` decimal(30,10) DEFAULT NULL,
  -- Último precio conocido de una unidad y su día. Van siempre con la cantidad.
  ADD COLUMN `precio` decimal(24,8) DEFAULT NULL,
  ADD COLUMN `precio_fecha` date DEFAULT NULL,
  -- 1 = no tiene precio de mercado (un préstamo, un piso): su valor se escribe a mano.
  ADD COLUMN `no_cotiza` bit(1) NOT NULL DEFAULT b'0';

-- Un precio por posición y día. Vale desde su fecha hasta la siguiente.
CREATE TABLE `inversion_precio` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `inversion_id` bigint NOT NULL,
  `fecha` date NOT NULL,
  `precio` decimal(24,8) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_inversion_precio` (`inversion_id`,`fecha`),
  CONSTRAINT `fk_inversion_precio_inversion` FOREIGN KEY (`inversion_id`) REFERENCES `inversion` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Cada compra, venta, aportación o retirada, desde ahora. Las anteriores no se
-- rellenan: no se sabe cómo fueron.
CREATE TABLE `inversion_operacion` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` char(36) NOT NULL,
  -- Sin clave foránea a propósito: la operación tiene que seguir cuando la
  -- posición se vende entera o se borra. Por eso guarda también cómo se llamaba.
  `inversion_id` bigint NOT NULL,
  `nombre` varchar(120) NOT NULL,
  `codigo` varchar(20) DEFAULT NULL,
  `tipo` varchar(12) NOT NULL,
  `fecha` date NOT NULL,
  `cantidad` decimal(30,10) DEFAULT NULL,
  `precio` decimal(24,8) DEFAULT NULL,
  -- Sin comisión ni impuestos, que van aparte. Siempre positivo.
  `importe` decimal(38,2) NOT NULL,
  `comision` decimal(38,2) DEFAULT NULL,
  `impuestos` decimal(38,2) DEFAULT NULL,
  -- En una venta o retirada, lo que baja el aportado. Ganancia realizada =
  -- importe - comisión - impuestos - aportado_baja.
  `aportado_baja` decimal(38,2) DEFAULT NULL,
  `cuenta_id` bigint DEFAULT NULL,
  -- El movimiento de efectivo que generó, si lo hubo.
  `transaccion_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_inversion_operacion_user` (`user_id`,`fecha`),
  KEY `idx_inversion_operacion_inversion` (`inversion_id`),
  CONSTRAINT `fk_inversion_operacion_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_inversion_operacion_cuenta` FOREIGN KEY (`cuenta_id`) REFERENCES `cuenta` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_inversion_operacion_transaccion` FOREIGN KEY (`transaccion_id`) REFERENCES `transaccion` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- De qué posición es un dividendo o un interés. Opcional y, como arriba, sin
-- clave foránea: lo cobrado no se olvida al vender la posición.
ALTER TABLE `transaccion`
  ADD COLUMN `inversion_id` bigint DEFAULT NULL,
  ADD KEY `idx_transaccion_inversion` (`inversion_id`);
