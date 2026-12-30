-- Tipo de deuda (hipoteca, préstamo personal...). Solo clasifica.
-- NULL = deuda anterior a este cambio, sin clasificar: no se rellena con un
-- valor por defecto para no inventar un dato que el usuario no ha dado.
ALTER TABLE `deuda`
  ADD COLUMN `tipo` varchar(30) DEFAULT NULL;
