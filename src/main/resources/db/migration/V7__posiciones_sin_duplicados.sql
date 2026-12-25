-- Un GPS que reintenta un envío no debe guardar dos veces la misma lectura: una por vehículo y hora.
-- El bloqueo impide que entre un duplicado entre la limpieza y la restricción. Las lecturas esperan a que termine.
LOCK TABLE positions IN SHARE ROW EXCLUSIVE MODE;

-- Queda la primera que llegó (el id menor); las demás se borran para siempre.
DELETE FROM positions p
 USING positions primera
 WHERE p.vehicle_id = primera.vehicle_id
   AND p.recorded_at = primera.recorded_at
   AND p.id > primera.id;

ALTER TABLE positions ADD CONSTRAINT positions_vehicle_recorded_key UNIQUE (vehicle_id, recorded_at);

-- El índice de la restricción tiene las mismas columnas y se recorre en ambos sentidos: este sobra.
DROP INDEX ix_positions_vehicle_recorded;
