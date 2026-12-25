-- Quien ya tenía cuenta podía hacer todo: queda como administrador para no perder acceso.
ALTER TABLE users
    ADD COLUMN role          TEXT    NOT NULL DEFAULT 'ADMIN' CHECK (role IN ('ADMIN', 'DRIVER')),
    -- El vehículo asignado. Vacío: el conductor todavía no ve ninguno.
    ADD COLUMN vehicle_id    BIGINT  REFERENCES vehicles (id),
    ADD COLUMN active        BOOLEAN NOT NULL DEFAULT TRUE,
    -- Sube al cambiar la clave: los tokens con una versión anterior dejan de servir.
    ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT users_vehicle_only_driver CHECK (role = 'DRIVER' OR vehicle_id IS NULL);

-- Sin valor por defecto: una cuenta nueva nunca es administradora por olvido.
ALTER TABLE users ALTER COLUMN role DROP DEFAULT;

-- La versión del usuario al iniciar la sesión. Las sesiones abiertas siguen sirviendo.
ALTER TABLE refresh_tokens ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;

-- El conductor pide las alertas más recientes de un solo vehículo.
CREATE INDEX ix_alerts_vehicle ON alerts (vehicle_id, created_at DESC, id DESC);
