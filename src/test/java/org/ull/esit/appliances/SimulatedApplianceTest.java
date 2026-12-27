package org.ull.esit.appliances;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the synthetic appliance profiles and deterministic reading cycles.
 */
class SimulatedApplianceTest {

    private static final Instant TIMESTAMP = Instant.parse("2026-01-01T10:15:30Z");

    @Test
    void producesDeterministicAndReasonableTelemetry() {
        List<SimulatedAppliance> appliances = List.of(
                SimulatedAppliance.fridge(),
                SimulatedAppliance.oven(),
                SimulatedAppliance.dishwasher());

        for (SimulatedAppliance appliance : appliances) {
            assertNotNull(appliance.id());
            assertFalse(appliance.id().isBlank());
            assertFalse(appliance.sensors().isEmpty());

            SimulatedReading first = appliance.nextReading(TIMESTAMP);
            assertEquals(appliance.id(), first.applianceId());
            assertEquals(TIMESTAMP, first.timestamp());
            assertTrue(Double.isFinite(first.temperature()));
            assertTrue(Double.isFinite(first.powerUsage()));
            assertNotNull(first.operatingState());

            for (int index = 0; index < 11; index++) {
                appliance.nextReading(TIMESTAMP);
            }
            assertEquals(first, appliance.nextReading(TIMESTAMP));
        }
    }

    @Test
    void rejectsNullTimestamp() {
        assertThrows(IllegalArgumentException.class,
                () -> SimulatedAppliance.fridge().nextReading(null));
    }
}
