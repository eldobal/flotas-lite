CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         TEXT        NOT NULL,
    password_hash TEXT        NOT NULL,
    name          TEXT        NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Único sin distinguir mayúsculas: Ana@x.cl y ana@x.cl son la misma cuenta.
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE vehicles (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plate            TEXT             NOT NULL UNIQUE,
    name             TEXT             NOT NULL,
    -- SHA-256 en hexadecimal: la clave original se muestra una sola vez y no se guarda.
    device_key_hash  TEXT             NOT NULL UNIQUE CHECK (device_key_hash ~ '^[0-9a-f]{64}$'),
    speed_limit_kmh  DOUBLE PRECISION NOT NULL CHECK (speed_limit_kmh > 0),
    active           BOOLEAN          NOT NULL DEFAULT TRUE,
    -- Copia de la última posición, para mostrar el mapa sin consultar el historial.
    -- Queda vacía hasta que el GPS envía su primera lectura.
    last_lat         DOUBLE PRECISION CHECK (last_lat BETWEEN -90 AND 90),
    last_lng         DOUBLE PRECISION CHECK (last_lng BETWEEN -180 AND 180),
    last_speed_kmh   DOUBLE PRECISION CHECK (last_speed_kmh >= 0),
    last_heading     DOUBLE PRECISION CHECK (last_heading >= 0 AND last_heading < 360),
    last_recorded_at TIMESTAMPTZ,
    created_at       TIMESTAMPTZ      NOT NULL DEFAULT now()
);

CREATE TABLE positions (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicle_id  BIGINT           NOT NULL REFERENCES vehicles (id),
    lat         DOUBLE PRECISION NOT NULL CHECK (lat BETWEEN -90 AND 90),
    lng         DOUBLE PRECISION NOT NULL CHECK (lng BETWEEN -180 AND 180),
    speed_kmh   DOUBLE PRECISION NOT NULL CHECK (speed_kmh >= 0),
    heading     DOUBLE PRECISION NOT NULL CHECK (heading >= 0 AND heading < 360),
    -- Hora que informa el GPS, que puede llegar con retraso.
    recorded_at TIMESTAMPTZ      NOT NULL
);

CREATE INDEX ix_positions_vehicle_recorded ON positions (vehicle_id, recorded_at DESC);

CREATE TABLE geofences (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           TEXT                    NOT NULL,
    -- 4326 = WGS84, las coordenadas del GPS. Orden de los puntos: longitud, latitud.
    area           geometry(Polygon, 4326) NOT NULL,
    alert_on_enter BOOLEAN                 NOT NULL DEFAULT TRUE,
    alert_on_exit  BOOLEAN                 NOT NULL DEFAULT TRUE,
    active         BOOLEAN                 NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ             NOT NULL DEFAULT now()
);

CREATE INDEX ix_geofences_area ON geofences USING GIST (area);

-- En qué zonas está cada vehículo ahora mismo.
CREATE TABLE vehicle_inside_geofences (
    vehicle_id  BIGINT NOT NULL REFERENCES vehicles (id),
    geofence_id BIGINT NOT NULL REFERENCES geofences (id),
    PRIMARY KEY (vehicle_id, geofence_id)
);

CREATE TABLE alerts (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type            TEXT             NOT NULL CHECK (type IN ('GEOFENCE_ENTER', 'GEOFENCE_EXIT', 'OVERSPEED')),
    vehicle_id      BIGINT           NOT NULL REFERENCES vehicles (id),
    geofence_id     BIGINT           REFERENCES geofences (id),
    message         TEXT             NOT NULL,
    lat             DOUBLE PRECISION NOT NULL,
    lng             DOUBLE PRECISION NOT NULL,
    created_at      TIMESTAMPTZ      NOT NULL DEFAULT now(),
    acknowledged_at TIMESTAMPTZ,
    -- Una alerta de velocidad no tiene geocerca; una de geocerca siempre la tiene.
    CHECK ((type = 'OVERSPEED') = (geofence_id IS NULL))
);

-- Índice parcial: solo contiene las alertas sin reconocer, que son las que se consultan a menudo.
CREATE INDEX ix_alerts_open ON alerts (created_at DESC) WHERE acknowledged_at IS NULL;
