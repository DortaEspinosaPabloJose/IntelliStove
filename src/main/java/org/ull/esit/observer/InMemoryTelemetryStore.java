package org.ull.esit.observer;

import org.ull.esit.model.SensorReading;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public final class InMemoryTelemetryStore implements ApplianceObserver {

    private final Map<String, List<SensorReading>> readingsByAppliance = new ConcurrentHashMap<>();

    @Override
    public void onApplianceUpdated(ApplianceEvent event) {
        SensorReading reading = event.reading();
        readingsByAppliance
                .computeIfAbsent(reading.applianceId(), applianceId -> new CopyOnWriteArrayList<>())
                .add(reading);
    }

    public List<SensorReading> readingsFor(String applianceId) {
        List<SensorReading> readings = readingsByAppliance.get(applianceId);
        return readings == null ? List.of() : List.copyOf(readings);
    }
}
