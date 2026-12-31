-- ============================================================================
-- Historial para que el patrimonio pasado sea real.
--
-- El saldo de una cuenta en cualquier día sale de sus movimientos, pero el valor
-- de las inversiones y lo pendiente de las deudas se sobrescribían sin dejar
-- rastro. Desde aquí se guardan. No se borra ni se cambia ningún dato: solo se
-- añade, y los valores de hoy pasan a ser el primer punto del historial.
-- ============================================================================

-- 1) Valor de las posiciones de cada cuenta de inversión (sin su efectivo).
--    Una fila vale desde su fecha hasta la siguiente. Va por cuenta y no por
--    posición para que mover, repartir o borrar una posición no cambie el pasado.
--    cuenta_id NULL = posiciones sin cuenta.
--    primera = la crea esta migración: antes de esa fecha había dinero, pero no
--    se sabe cuánto.
CREATE TABLE `inversion_valor` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` char(36) NOT NULL,
  `cuenta_id` bigint DEFAULT NULL,
  `fecha` date NOT NULL,
  `valor` decimal(38,2) NOT NULL,
  `primera` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_inversion_valor` (`user_id`,`cuenta_id`,`fecha`),
  KEY `idx_inversion_valor_cuenta` (`cuenta_id`),
  CONSTRAINT `fk_inversion_valor_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_inversion_valor_cuenta` FOREIGN KEY (`cuenta_id`) REFERENCES `cuenta` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `inversion_valor` (`user_id`, `cuenta_id`, `fecha`, `valor`, `primera`)
SELECT `user_id`, `cuenta_id`, CURRENT_DATE, SUM(`capital_total`), b'1'
FROM `inversion`
GROUP BY `user_id`, `cuenta_id`;

-- 2) Cambios de lo pendiente de una deuda: los pagos (con su fecha) y los
--    ajustes al editarla. historial_desde = desde cuándo se sabe lo pendiente.
--    historial_incompleto = la deuda ya existía antes de guardar el historial.
ALTER TABLE `deuda`
  ADD COLUMN `historial_desde` date NULL,
  ADD COLUMN `historial_incompleto` bit(1) NOT NULL DEFAULT b'0';

UPDATE `deuda` SET `historial_desde` = CURRENT_DATE, `historial_incompleto` = b'1';

ALTER TABLE `deuda` MODIFY COLUMN `historial_desde` date NOT NULL;

CREATE TABLE `deuda_cambio` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `deuda_id` bigint NOT NULL,
  `tipo` varchar(10) NOT NULL,
  `fecha` date NOT NULL,
  -- Lo que cambia lo pendiente: negativo en un pago.
  `importe` decimal(38,2) NOT NULL,
  `transaccion_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_deuda_cambio_deuda` (`deuda_id`),
  KEY `idx_deuda_cambio_transaccion` (`transaccion_id`),
  CONSTRAINT `fk_deuda_cambio_deuda` FOREIGN KEY (`deuda_id`) REFERENCES `deuda` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_deuda_cambio_transaccion` FOREIGN KEY (`transaccion_id`) REFERENCES `transaccion` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 3) Cómo se ve cada cuenta en la sección Cuentas.
CREATE TABLE `grupo_cuenta` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` char(36) NOT NULL,
  `nombre` varchar(60) NOT NULL,
  `de_deudas` bit(1) NOT NULL DEFAULT b'0',
  PRIMARY KEY (`id`),
  KEY `idx_grupo_cuenta_user` (`user_id`),
  CONSTRAINT `fk_grupo_cuenta_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE `cuenta`
  ADD COLUMN `oculta` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `excluida` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `cerrada_el` date DEFAULT NULL,
  ADD COLUMN `grupo_id` bigint DEFAULT NULL,
  ADD CONSTRAINT `fk_cuenta_grupo` FOREIGN KEY (`grupo_id`) REFERENCES `grupo_cuenta` (`id`) ON DELETE SET NULL;

ALTER TABLE `deuda`
  ADD COLUMN `oculta` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `excluida` bit(1) NOT NULL DEFAULT b'0',
  ADD COLUMN `grupo_id` bigint DEFAULT NULL,
  ADD CONSTRAINT `fk_deuda_grupo` FOREIGN KEY (`grupo_id`) REFERENCES `grupo_cuenta` (`id`) ON DELETE SET NULL;
