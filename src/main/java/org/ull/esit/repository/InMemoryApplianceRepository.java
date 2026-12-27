package org.ull.esit.repository;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.SensorReading;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe, in-memory store for registered appliances and their latest telemetry
 * readings.
 *
 * <p>Data is held only for the lifetime of the server instance and is not persisted.</p>
 */
public final class InMemoryApplianceRepository {

    private final Map<String, Appliance> appliances = new ConcurrentHashMap<>();
    private final Map<String, SensorReading> latestReadings = new ConcurrentHashMap<>();

    /**
     * Registers an appliance if no appliance with the same identifier exists.
     *
     * @param appliance the appliance to store; must not be {@code null}
     * @return {@code true} if the appliance was added, {@code false} if an appliance with
     *         the same identifier was already present
     * @throws IllegalArgumentException if {@code appliance} is {@code null}
     */
    public boolean add(Appliance appliance) {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
        return appliances.putIfAbsent(appliance.id(), appliance) == null;
    }

    /**
     * Finds an appliance by its identifier.
     *
     * @param applianceId the appliance identifier
     * @return the matching appliance, or an empty optional when not registered
     */
    public Optional<Appliance> findById(String applianceId) {
        return Optional.ofNullable(appliances.get(applianceId));
    }

    /**
     * Returns all registered appliances sorted by identifier.
     *
     * @return an immutable list of appliances ordered by {@link Appliance#id()}
     */
    public List<Appliance> findAll() {
        return appliances.values().stream()
                .sorted(Comparator.comparing(Appliance::id))
                .toList();
    }

    /**
     * Stores the most recent telemetry reading for an appliance, replacing any previous
     * value.
     *
     * @param applianceId the appliance identifier
     * @param reading     the latest reading
     */
    public void saveLatestReading(String applianceId, SensorReading reading) {
        latestReadings.put(applianceId, reading);
    }

    /**
     * Finds the most recent reading stored for an appliance.
     *
     * @param applianceId the appliance identifier
     * @return the latest reading, or an empty optional when none has been stored
     */
    public Optional<SensorReading> findLatestReading(String applianceId) {
        return Optional.ofNullable(latestReadings.get(applianceId));
    }
}
