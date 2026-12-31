-- ============================================================================
-- Grupos de categorías, orden a mano e icono.
--
-- Solo se añade: ninguna categoría cambia de nombre, tipo, familia ni color, y
-- todas empiezan sin grupo y sin icono.
-- ============================================================================

CREATE TABLE `categoria_grupo` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` char(36) NOT NULL,
  `nombre` varchar(40) NOT NULL,
  -- Un grupo es de gastos, de ingresos o de inversiones, como sus categorías.
  `tipo_movimiento` varchar(20) NOT NULL,
  `orden` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_categoria_grupo_user` (`user_id`),
  CONSTRAINT `fk_categoria_grupo_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Al borrar un grupo, sus categorías se quedan sin grupo.
ALTER TABLE `categoria`
  ADD COLUMN `grupo_id` bigint NULL,
  ADD COLUMN `orden` int NOT NULL DEFAULT 0,
  ADD COLUMN `icono` varchar(40) NULL,
  ADD CONSTRAINT `fk_categoria_grupo` FOREIGN KEY (`grupo_id`) REFERENCES `categoria_grupo` (`id`) ON DELETE SET NULL;

-- El primer orden es el alfabético, el que ya tenían los desplegables.
UPDATE `categoria` c
JOIN (
  SELECT `id`, ROW_NUMBER() OVER (PARTITION BY `user_id`, `tipo_movimiento` ORDER BY `nombre`, `id`) AS n
  FROM `categoria`
) o ON o.`id` = c.`id`
SET c.`orden` = o.n;
