package cl.baldovinos.flotas.simulator;

import cl.baldovinos.flotas.auth.User;
import cl.baldovinos.flotas.auth.UserRepository;
import cl.baldovinos.flotas.common.RandomKeys;
import cl.baldovinos.flotas.geofences.GeofenceRequests;
import cl.baldovinos.flotas.geofences.GeofenceService;
import cl.baldovinos.flotas.geofences.GeoPolygon;
import cl.baldovinos.flotas.vehicles.Vehicle;
import cl.baldovinos.flotas.vehicles.VehicleRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.ApplicationArguments;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Solo con el perfil demo: crea el usuario, dos geocercas y los tres vehículos simulados.
 * Es idempotente: cada elemento se crea solo si falta.
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    static final String EMAIL = "demo@flotas.dev";
    static final String[] GEOCERCAS = {"Centro de distribución Providencia", "Parque O'Higgins (zona sur)"};

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final VehicleRepository vehicles;
    private final GeofenceService geofences;
    private final String clave;

    DemoDataSeeder(UserRepository users, PasswordEncoder passwords, VehicleRepository vehicles,
            GeofenceService geofences, @Value("${app.demo.password:}") String clave) {
        this.users = users;
        this.passwords = passwords;
        this.vehicles = vehicles;
        this.geofences = geofences;
        this.clave = clave;
    }

    /**
     * Clave GPS fija de los vehículos simulados. Solo existe en el perfil demo: la clave de un vehículo real
     * se muestra una vez y nunca se guarda en claro.
     */
    public static String claveDe(String placa) {
        return "demo-" + placa.toLowerCase(Locale.ROOT);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.findByEmailIgnoreCase(EMAIL).isEmpty()) {
            // shortcut: sin DEMO_PASSWORD no hay usuario demo; se falla al arrancar en vez de usar una clave fija.
            if (clave.isBlank()) {
                throw new IllegalStateException("Define DEMO_PASSWORD para el perfil demo");
            }
            users.save(new User(EMAIL, passwords.encode(clave), "Demo"));
        }
        for (var nombre : GEOCERCAS) {
            if (geofences.list().stream().noneMatch(g -> g.name().equals(nombre))) {
                geofences.create(new GeofenceRequests.Create(nombre, zona(nombre), null, null));
            }
        }
        for (var ruta : Routes.todas()) {
            if (!vehicles.existsByPlate(ruta.placa())) {
                vehicles.save(new Vehicle(ruta.placa(), ruta.nombre(), ruta.limiteKmh(),
                        RandomKeys.hash(claveDe(ruta.placa()))));
            }
        }
    }

    // Rectángulos aproximados sobre cada zona. Las rutas los cruzan para generar entradas y salidas.
    private static GeoPolygon zona(String nombre) {
        return nombre.startsWith("Centro")
                ? rectangulo(-33.4400, -33.4250, -70.6250, -70.6080)
                : rectangulo(-33.4800, -33.4600, -70.6700, -70.6560);
    }

    private static GeoPolygon rectangulo(double latMin, double latMax, double lngMin, double lngMax) {
        var anillo = List.of(
                List.of(lngMin, latMin), List.of(lngMax, latMin), List.of(lngMax, latMax),
                List.of(lngMin, latMax), List.of(lngMin, latMin));
        return new GeoPolygon("Polygon", List.of(anillo));
    }
}
