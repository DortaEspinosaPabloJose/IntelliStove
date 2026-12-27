package org.ull.esit.observer;

import org.ull.esit.model.SensorReading;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Observer that keeps an in-memory history of telemetry readings per appliance.
 *
 * <p>Readings are stored in notification order using thread-safe collections. The data
 * is not persisted and is lost when the server stops.</p>
 */
public final class InMemoryTelemetryStore implements ApplianceObserver {

    private final Map<String, List<SensorReading>> readingsByAppliance = new ConcurrentHashMap<>();

    /**
     * Appends the event's reading to the history of its appliance.
     *
     * @param event the published appliance event
     */
    @Override
    public void onApplianceUpdated(ApplianceEvent event) {
        SensorReading reading = event.reading();
        readingsByAppliance
                .computeIfAbsent(reading.applianceId(), applianceId -> new CopyOnWriteArrayList<>())
                .add(reading);
    }

    /**
     * Returns an immutable snapshot of the readings stored for an appliance.
     *
     * @param applianceId the appliance identifier
     * @return the readings in notification order, or an empty list when none are stored
     */
    public List<SensorReading> readingsFor(String applianceId) {
        List<SensorReading> readings = readingsByAppliance.get(applianceId);
        return readings == null ? List.of() : List.copyOf(readings);
    }
}
