-- created_at es cuándo llegó la alerta; occurred_at, cuándo pasó. Difieren si el GPS envió sus lecturas con retraso.
ALTER TABLE alerts ADD COLUMN occurred_at TIMESTAMPTZ NOT NULL DEFAULT now();
-- De las anteriores solo se sabe cuándo llegaron.
UPDATE alerts SET occurred_at = created_at;

-- Cada lectura con exceso pregunta si ya hubo un aviso hace poco.
CREATE INDEX ix_alerts_overspeed ON alerts (vehicle_id, occurred_at) WHERE type = 'OVERSPEED';

-- Un vehículo reactivado no estuvo callado mientras estaba desactivado: su silencio cuenta desde aquí.
ALTER TABLE vehicles ADD COLUMN reactivated_at TIMESTAMPTZ;
