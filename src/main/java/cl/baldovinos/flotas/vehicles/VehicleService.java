package cl.baldovinos.flotas.vehicles;

import cl.baldovinos.flotas.auth.CurrentUser;
import cl.baldovinos.flotas.common.ConflictException;
import cl.baldovinos.flotas.common.NotFoundException;
import cl.baldovinos.flotas.common.RandomKeys;
import java.util.List;
import java.util.Locale;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Las reglas de los vehículos. No sabe nada de HTTP. */
@Service
@Transactional
public class VehicleService {

    private final VehicleRepository vehicles;

    VehicleService(VehicleRepository vehicles) {
        this.vehicles = vehicles;
    }

    public VehicleResponse.Created create(VehicleRequests.Create request) {
        var key = RandomKeys.generate();
        var vehicle = new Vehicle(normalize(request.plate()), request.name().strip(),
                request.speedLimitKmh(), RandomKeys.hash(key));
        return new VehicleResponse.Created(VehicleResponse.from(save(vehicle)), key);
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> list(CurrentUser usuario) {
        if (!usuario.isAdmin()) {
            return usuario.vehicleId() == null ? List.of() : List.of(get(usuario.vehicleId()));
        }
        return vehicles.findAllByOrderByPlate().stream().map(VehicleResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public VehicleResponse get(long id) {
        return VehicleResponse.from(find(id));
    }

    public VehicleResponse update(long id, VehicleRequests.Update request) {
        var vehicle = find(id);
        vehicle.update(normalize(request.plate()), request.name().strip(),
                request.speedLimitKmh(), request.active());
        return VehicleResponse.from(save(vehicle));
    }

    public void deactivate(long id) {
        find(id).deactivate(); // Hibernate guarda el cambio al cerrar la transacción.
    }

    public VehicleResponse.Created regenerateKey(long id) {
        var key = RandomKeys.generate();
        var vehicle = find(id);
        vehicle.changeDeviceKeyHash(RandomKeys.hash(key));
        return new VehicleResponse.Created(VehicleResponse.from(vehicle), key);
    }

    private Vehicle find(long id) {
        return vehicles.findById(id)
                .orElseThrow(() -> new NotFoundException("No existe el vehículo " + id));
    }

    private Vehicle save(Vehicle vehicle) {
        try {
            // flush: envía el SQL ahora, para que una patente repetida falle dentro de este try.
            return vehicles.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException cause
                    && "vehicles_plate_key".equals(cause.getConstraintName())) {
                throw new ConflictException("Ya existe un vehículo con la patente " + vehicle.getPlate());
            }
            throw e;
        }
    }

    private static String normalize(String plate) {
        return plate.strip().toUpperCase(Locale.ROOT);
    }
}
