-- El listado completo de alertas pide las más recientes: con este orden lee solo las que devuelve.
CREATE INDEX ix_alerts_created ON alerts (created_at DESC, id DESC);
