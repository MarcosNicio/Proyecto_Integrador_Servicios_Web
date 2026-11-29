-- =============================================================================
-- MIGRACIÓN 002: ajustes en CITAS para sala de espera, cancelación y NO_SHOW
-- Para bases creadas ANTES de este cambio (no borra datos). Las bases nuevas
-- creadas con veterinaria_db.sql ya lo incluyen: no hace falta correrla.
--
--   psql -U postgres -h localhost -p 5433 -d veterinaria_db -f database/migraciones/002_citas_sala_espera_cancelacion_noshow.sql
--
-- Es todo o nada (transaccional) e idempotente para columnas, índice y CHECK.
-- =============================================================================

BEGIN;

-- 1. Hora real de llegada del paciente al pasar a EN_SALA_ESPERA (orden de atención en sala)
ALTER TABLE CITAS ADD COLUMN IF NOT EXISTS hora_llegada TIMESTAMP NULL;

-- 2. Motivo estructurado y obligatorio al cancelar una cita (separado de notas operativas)
ALTER TABLE CITAS ADD COLUMN IF NOT EXISTS motivo_cancelacion VARCHAR(255) NULL;

-- 3. Ampliación del CHECK de estado para soportar NO_SHOW (cliente no se presentó y libera horario)
-- Se busca dinámicamente el nombre real del constraint sobre CITAS.estado antes de eliminarlo
-- para no depender de nombres autogenerados por PostgreSQL (ej. citas_estado_check).
DO $$
DECLARE
    v_constraint_name TEXT;
BEGIN
    SELECT c.conname INTO v_constraint_name
    FROM pg_constraint c
    JOIN pg_attribute a
      ON a.attrelid = c.conrelid
     AND a.attnum = ANY (c.conkey)
    WHERE c.conrelid = 'citas'::regclass
      AND c.contype = 'c'
      AND a.attname = 'estado'
    LIMIT 1;

    IF v_constraint_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE CITAS DROP CONSTRAINT %I', v_constraint_name);
    END IF;
END $$;

ALTER TABLE CITAS
    ADD CONSTRAINT chk_cita_estado
    CHECK (estado IN ('PENDIENTE', 'EN_SALA_ESPERA', 'EN_ATENCION', 'COMPLETADA', 'CANCELADA', 'NO_SHOW'));

-- Índice para consultar y ordenar rápidamente los pacientes actualmente en sala de espera
CREATE INDEX IF NOT EXISTS idx_citas_estado_hora_llegada ON CITAS (estado, hora_llegada);

COMMIT;
