package org.ull.esit.repository;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.SensorReading;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryApplianceRepository {

    private final Map<String, Appliance> appliances = new ConcurrentHashMap<>();
    private final Map<String, SensorReading> latestReadings = new ConcurrentHashMap<>();

    public boolean add(Appliance appliance) {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
        return appliances.putIfAbsent(appliance.id(), appliance) == null;
    }

    public Optional<Appliance> findById(String applianceId) {
        return Optional.ofNullable(appliances.get(applianceId));
    }

    public List<Appliance> findAll() {
        return appliances.values().stream()
                .sorted(Comparator.comparing(Appliance::id))
                .toList();
    }

    public void saveLatestReading(String applianceId, SensorReading reading) {
        latestReadings.put(applianceId, reading);
    }

    public Optional<SensorReading> findLatestReading(String applianceId) {
        return Optional.ofNullable(latestReadings.get(applianceId));
    }
}
