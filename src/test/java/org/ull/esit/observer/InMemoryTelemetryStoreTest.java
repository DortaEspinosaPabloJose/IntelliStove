package org.ull.esit.observer;

import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.SensorReading;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies per-appliance reading storage in {@link InMemoryTelemetryStore}.
 */
class InMemoryTelemetryStoreTest {

    @Test
    void storesReadingsInNotificationOrder() {
        InMemoryTelemetryStore store = new InMemoryTelemetryStore();
        Appliance appliance = new Appliance.Builder()
                .id("fridge-1").name("Fridge").type("refrigerator").build();
        SensorReading first = reading(Instant.parse("2026-01-01T10:00:00Z"), 4.0);
        SensorReading second = reading(Instant.parse("2026-01-01T10:05:00Z"), 5.0);

        store.onApplianceUpdated(new ApplianceEvent(appliance, first));
        store.onApplianceUpdated(new ApplianceEvent(appliance, second));

        assertEquals(List.of(first, second), store.readingsFor("fridge-1"));
        assertTrue(store.readingsFor("unknown").isEmpty());
    }

    private static SensorReading reading(Instant timestamp, double temperature) {
        return new SensorReading.Builder()
                .applianceId("fridge-1")
                .timestamp(timestamp)
                .temperature(temperature)
                .build();
    }
}
