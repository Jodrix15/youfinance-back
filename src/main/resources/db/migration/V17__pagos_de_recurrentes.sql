-- ============================================================================
-- Pagos de recurrentes y suscripciones: qué movimiento paga qué mes.
--
-- Solo es un enlace: el importe, la fecha y la cuenta se leen siempre del
-- movimiento, así que no hay cifras repetidas que puedan dejar de cuadrar.
-- Borrar el movimiento o el recurrente borra el enlace, nunca el otro lado.
--
-- `mes` es el día 1 del mes que se paga, que puede no ser el del movimiento
-- (el recibo de enero cargado el 1 de febrero).
--
-- `parte` es 0 salvo que el movimiento se partiera después en varios: las demás
-- partes siguen pagando ese mes, y así lo pagado es la suma y no solo la primera.
--
-- No se rellena nada con los datos que ya hay: de los pagos anteriores no
-- consta cuál es su movimiento, y no se supone.
-- ============================================================================

CREATE TABLE `recurrente_pago` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `gasto_recurrente_id` bigint NOT NULL,
  `transaccion_id` bigint NOT NULL,
  `mes` date NOT NULL,
  `parte` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_recurrente_pago_mes` (`gasto_recurrente_id`, `mes`, `parte`),
  UNIQUE KEY `uk_recurrente_pago_transaccion` (`transaccion_id`),
  CONSTRAINT `fk_recurrente_pago_gasto` FOREIGN KEY (`gasto_recurrente_id`)
    REFERENCES `gasto_recurrente` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_recurrente_pago_transaccion` FOREIGN KEY (`transaccion_id`)
    REFERENCES `transaccion` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
