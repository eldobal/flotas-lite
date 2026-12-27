package cl.baldovinos.flotas.geofences;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** SQL escrito a mano: aquí PostGIS hace el trabajo y conviene verlo. */
@Repository
class GeofenceRepository {

    private static final String SELECT = """
            select id, name, ST_AsGeoJSON(area) as area, alert_on_enter, alert_on_exit, active, created_at
              from geofences
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    GeofenceRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Detecta lo que GeoShapes no ve, como un polígono que se cruza a sí mismo. */
    boolean isValid(GeoPolygon area) {
        return jdbc.sql("select ST_IsValid(ST_GeomFromGeoJSON(cast(:area as text)))")
                .param("area", json.writeValueAsString(area))
                .query(Boolean.class).single();
    }

    long insert(GeofenceRequests.Create g) {
        return jdbc.sql("""
                insert into geofences (name, area, alert_on_enter, alert_on_exit)
                values (:name, ST_GeomFromGeoJSON(cast(:area as text)), :onEnter, :onExit)
                returning id
                """)
                .param("name", g.name().strip())
                .param("area", json.writeValueAsString(g.area()))
                .param("onEnter", g.alertOnEnter())
                .param("onExit", g.alertOnExit())
                .query(Long.class).single();
    }

    /** Devuelve false si la geocerca no existe. */
    boolean update(long id, GeofenceRequests.Update g) {
        return jdbc.sql("""
                update geofences
                   set name = :name, area = ST_GeomFromGeoJSON(cast(:area as text)),
                       alert_on_enter = :onEnter, alert_on_exit = :onExit, active = :active
                 where id = :id
                """)
                .param("id", id)
                .param("name", g.name().strip())
                .param("area", json.writeValueAsString(g.area()))
                .param("onEnter", g.alertOnEnter())
                .param("onExit", g.alertOnExit())
                .param("active", g.active())
                .update() > 0;
    }

    /** Devuelve false si la geocerca no existe. */
    boolean deactivate(long id) {
        return jdbc.sql("update geofences set active = false where id = :id").param("id", id).update() > 0;
    }

    List<Geofence> findAll() {
        return jdbc.sql(SELECT + " order by name, id").query(this::map).list();
    }

    Optional<Geofence> findById(long id) {
        return jdbc.sql(SELECT + " where id = :id").param("id", id).query(this::map).optional();
    }

    /** Geocercas activas que contienen el punto. */
    // for share: nadie puede desactivar esas geocercas hasta que termine esta lectura.
    Set<Long> findActiveContaining(double lat, double lng) {
        return jdbc.sql("""
                select id from geofences
                 where active and ST_Contains(area, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326))
                   for share
                """)
                .param("lng", lng)
                .param("lat", lat)
                .query(Long.class).set();
    }

    /** Geocercas donde estaba el vehículo en su lectura anterior. */
    Set<Long> findInside(long vehicleId) {
        return jdbc.sql("select geofence_id from vehicle_inside_geofences where vehicle_id = :vehicleId")
                .param("vehicleId", vehicleId)
                .query(Long.class).set();
    }

    /** De las geocercas donde estaba, las activas que siguen a menos de esos metros del punto. */
    Set<Long> findInsideWithin(long vehicleId, double lat, double lng, double meters) {
        return jdbc.sql("""
                select g.id from vehicle_inside_geofences v join geofences g on g.id = v.geofence_id
                 where v.vehicle_id = :vehicleId and g.active
                   and ST_DWithin(cast(g.area as geography), cast(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) as geography), :meters)
                """)
                .param("vehicleId", vehicleId)
                .param("lng", lng)
                .param("lat", lat)
                .param("meters", meters)
                .query(Long.class).set();
    }

    void addInside(long vehicleId, long geofenceId) {
        jdbc.sql("insert into vehicle_inside_geofences (vehicle_id, geofence_id) values (:vehicleId, :geofenceId)")
                .param("vehicleId", vehicleId).param("geofenceId", geofenceId).update();
    }

    void removeInside(long vehicleId, long geofenceId) {
        jdbc.sql("""
                delete from vehicle_inside_geofences where vehicle_id = :vehicleId and geofence_id = :geofenceId
                """)
                .param("vehicleId", vehicleId).param("geofenceId", geofenceId).update();
    }

    void removeAllInside(long geofenceId) {
        jdbc.sql("delete from vehicle_inside_geofences where geofence_id = :geofenceId")
                .param("geofenceId", geofenceId).update();
    }

    private Geofence map(ResultSet rs, int row) throws SQLException {
        return new Geofence(rs.getLong("id"), rs.getString("name"),
                json.readValue(rs.getString("area"), GeoPolygon.class),
                rs.getBoolean("alert_on_enter"), rs.getBoolean("alert_on_exit"), rs.getBoolean("active"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
