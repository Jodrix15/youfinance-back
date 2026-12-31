-- Tabla nueva: no cambia ningún dato que ya exista.
--
-- «Recordar»: este texto, en el extracto de esta cuenta, es una transferencia con la otra.
CREATE TABLE `transferencia_recordada` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `cuenta_id` bigint NOT NULL,
  -- En minúsculas, sin acentos y sin espacios de más. Se compara tal cual.
  `texto` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `otra_cuenta_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_transferencia_recordada` (`cuenta_id`,`texto`),
  KEY `idx_transferencia_recordada_otra` (`otra_cuenta_id`),
  CONSTRAINT `fk_transferencia_recordada_cuenta` FOREIGN KEY (`cuenta_id`) REFERENCES `cuenta` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_transferencia_recordada_otra` FOREIGN KEY (`otra_cuenta_id`) REFERENCES `cuenta` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
