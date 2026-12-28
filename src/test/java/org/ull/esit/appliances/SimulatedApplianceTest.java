package org.ull.esit.appliances;

import org.junit.jupiter.api.Test;

import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.OperatingState;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskType;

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
                SimulatedAppliance.dishwasher(),
                SimulatedAppliance.stove());

        for (SimulatedAppliance appliance : appliances) {
            assertNotNull(appliance.id());
            assertFalse(appliance.id().isBlank());
            assertFalse(appliance.sensors().isEmpty());
            assertFalse(appliance.capabilities().isEmpty());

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
    void stoveAdvertisesLevelAndWarmCapabilities() {
        SimulatedAppliance stove = SimulatedAppliance.stove();

        assertEquals("stove-1", stove.id());
        assertEquals("stove", stove.type());
        assertTrue(stove.capabilities().contains(ApplianceCapability.USAGE_TRACKING));
        assertTrue(stove.capabilities().contains(ApplianceCapability.START_AT_LEVEL));
        assertTrue(stove.capabilities().contains(ApplianceCapability.KEEP_WARM));
        assertFalse(stove.capabilities().contains(ApplianceCapability.BAKE_AT_TEMPERATURE));
    }

    @Test
    void taskEffectsOverrideTelemetryAndCompleteWhenFinished() {
        SimulatedAppliance stove = SimulatedAppliance.stove();
        Instant startedAt = TIMESTAMP;
        stove.beginTask(TaskType.START_AT_LEVEL,
                new TaskParameters(1, 4, null, null, null), startedAt);

        assertTrue(stove.hasActiveTask());
        SimulatedReading first = stove.nextReading(startedAt);
        SimulatedReading later = stove.nextReading(startedAt.plusSeconds(20));
        assertEquals(TIMESTAMP, first.timestamp());
        assertTrue(later.temperature() > first.temperature());
        assertFalse(stove.isTaskComplete(startedAt.plusSeconds(20)));
        assertTrue(stove.isTaskComplete(startedAt.plusSeconds(60)));

        stove.clearTask();
        assertFalse(stove.hasActiveTask());
        assertFalse(stove.isTaskComplete(startedAt.plusSeconds(120)));
    }

    @Test
    void preheatCompletesWhenTargetTemperatureIsReached() {
        SimulatedAppliance stove = SimulatedAppliance.stove();
        Instant startedAt = TIMESTAMP;
        stove.beginTask(TaskType.PREHEAT,
                new TaskParameters(null, null, 42.0, null, null), startedAt);

        stove.nextReading(startedAt);
        assertFalse(stove.isTaskComplete(startedAt));
        stove.nextReading(startedAt.plusSeconds(15));
        assertTrue(stove.isTaskComplete(startedAt.plusSeconds(15)));
    }

    @Test
    void ovenAndStoveStayOffUntilTaskRuns() {
        List<SimulatedAppliance> appliances = List.of(
                SimulatedAppliance.oven(),
                SimulatedAppliance.stove());

        for (SimulatedAppliance appliance : appliances) {
            for (int index = 0; index < 12; index++) {
                SimulatedReading reading = appliance.nextReading(
                        TIMESTAMP.plusSeconds(index * 2L));
                assertEquals(OperatingState.OFF, reading.operatingState());
                assertEquals(0.0, reading.powerUsage());
            }

            Instant startedAt = TIMESTAMP.plusSeconds(30);
            appliance.beginTask(TaskType.PREHEAT,
                    new TaskParameters(null, null, 100.0, null, null), startedAt);
            SimulatedReading active = appliance.nextReading(startedAt.plusSeconds(5));
            assertEquals(OperatingState.ON, active.operatingState());
            assertTrue(active.powerUsage() > 0.0);

            appliance.clearTask();
            SimulatedReading idle = appliance.nextReading(startedAt.plusSeconds(10));
            assertEquals(OperatingState.OFF, idle.operatingState());
            assertEquals(0.0, idle.powerUsage());
        }
    }

    @Test
    void rejectsNullTimestamp() {
        assertThrows(IllegalArgumentException.class,
                () -> SimulatedAppliance.fridge().nextReading(null));
    }
}
