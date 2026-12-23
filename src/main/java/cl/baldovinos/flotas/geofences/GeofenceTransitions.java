package cl.baldovinos.flotas.geofences;

import java.util.HashSet;
import java.util.Set;

/** A qué geocercas entró y de cuáles salió un vehículo entre dos lecturas. */
record GeofenceTransitions(Set<Long> entered, Set<Long> exited) {

    static GeofenceTransitions between(Set<Long> before, Set<Long> now) {
        var entered = new HashSet<>(now);
        entered.removeAll(before);
        var exited = new HashSet<>(before);
        exited.removeAll(now);
        return new GeofenceTransitions(entered, exited);
    }
}
