-- El usuario ha elegido que el precio de la posición llegue solo. Las que hay siguen a mano.
ALTER TABLE inversion ADD COLUMN precio_automatico BIT(1) NOT NULL DEFAULT b'0';
