-- Nuevo tipo de alerta: un vehículo activo que dejó de enviar lecturas. Como OVERSPEED, no tiene geocerca.
ALTER TABLE alerts DROP CONSTRAINT alerts_type_check;
ALTER TABLE alerts ADD CONSTRAINT alerts_type_check
    CHECK (type IN ('GEOFENCE_ENTER', 'GEOFENCE_EXIT', 'OVERSPEED', 'NO_SIGNAL'));
ALTER TABLE alerts DROP CONSTRAINT alerts_check;
ALTER TABLE alerts ADD CONSTRAINT alerts_check
    CHECK ((type IN ('OVERSPEED', 'NO_SIGNAL')) = (geofence_id IS NULL));
-- Para saber rápido si un silencio ya fue avisado.
CREATE INDEX ix_alerts_no_signal ON alerts (vehicle_id, created_at) WHERE type = 'NO_SIGNAL';
