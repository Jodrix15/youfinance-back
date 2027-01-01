-- ============================================================================
-- Trofeos: sustituyen a los logros.
--
-- Cuándo se consiguió cada uno sale del historial, no de cuándo se abrió la
-- app. Aquí se guarda lo que no se puede volver a calcular: que ya se consiguió
-- (aunque después se borren los datos) y si ya se ha avisado.
--
-- `logro_usuario` no se toca: de ahí salen la fecha de los primeros pasos y el
-- rango que ya tenía cada usuario, para que nadie empiece más abajo.
-- ============================================================================

CREATE TABLE `trofeo_usuario` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` char(36) NOT NULL,
  `codigo` varchar(40) NOT NULL,
  `fecha` date NOT NULL,
  -- Falso hasta que el usuario ha visto el aviso.
  `visto` bit(1) NOT NULL DEFAULT b'0',
  -- Desde cuándo está por debajo. Solo en los que no se pueden recalcular mes a mes.
  `bajo_desde` date DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trofeo_usuario` (`user_id`,`codigo`),
  CONSTRAINT `fk_trofeo_usuario_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `rango_usuario` (
  `user_id` char(36) NOT NULL,
  -- Nivel con el que empezó y en qué mes: el rango de los logros antiguos.
  `inicial` int NOT NULL,
  `inicial_mes` date NOT NULL,
  `mejor` int NOT NULL,
  `mejor_mes` date NOT NULL,
  -- El más alto del que ya se ha avisado. Nunca baja.
  `visto` int NOT NULL,
  -- Cierto hasta que se ve el resumen de lo que ya contaba el historial.
  `primera_vez` bit(1) NOT NULL,
  PRIMARY KEY (`user_id`),
  CONSTRAINT `fk_rango_usuario_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
