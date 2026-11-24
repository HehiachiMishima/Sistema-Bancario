-- Ejecutar en la base de la aplicación antes de desplegar el nuevo motor.
ALTER TABLE transaccion_reglas MODIFY COLUMN aprobada BOOLEAN NULL COMMENT 'TRUE = pasa, FALSE = falla, NULL = sin historial para evaluar.';

-- Solo las evaluaciones antiguas que registraron explícitamente la ausencia de historial.
UPDATE transaccion_reglas
SET aprobada = NULL
WHERE aprobada = FALSE
  AND ((regla IN ('R1', 'R2') AND detalle = 'La cuenta origen aun no tiene historial de movimientos.')
    OR (regla = 'R3' AND detalle = 'La cuenta origen aun no tiene historial de montos.'));
