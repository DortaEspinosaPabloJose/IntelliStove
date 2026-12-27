package org.ull.esit.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies construction and validation rules of {@link SensorReading}.
 */
class SensorReadingTest {

    private static final Instant TIMESTAMP = Instant.parse("2026-01-01T10:15:30Z");

    @Test
    void buildsReadingWithAllMeasurements() {
        SensorReading reading = new SensorReading.Builder()
                .applianceId("fridge-1")
                .timestamp(TIMESTAMP)
                .temperature(4.5)
                .powerUsage(120.0)
                .operatingState(OperatingState.ON)
                .build();

        assertEquals("fridge-1", reading.applianceId());
        assertEquals(TIMESTAMP, reading.timestamp());
        assertEquals(4.5, reading.temperature());
        assertEquals(120.0, reading.powerUsage());
        assertEquals(OperatingState.ON, reading.operatingState());
    }

    @Test
    void buildsReadingWithSingleMeasurement() {
        SensorReading reading = new SensorReading.Builder()
                .applianceId("fridge-1")
                .timestamp(TIMESTAMP)
                .temperature(4.5)
                .build();

        assertEquals(4.5, reading.temperature());
        assertNull(reading.powerUsage());
        assertNull(reading.operatingState());
    }

    @Test
    void rejectsMissingRequiredFields() {
        assertThrows(IllegalArgumentException.class, () -> new SensorReading.Builder()
                .timestamp(TIMESTAMP).temperature(4.5).build());
        assertThrows(IllegalArgumentException.class, () -> new SensorReading.Builder()
                .applianceId("fridge-1").temperature(4.5).build());
    }

    @Test
    void rejectsReadingWithoutMeasurements() {
        assertThrows(IllegalArgumentException.class, () -> new SensorReading.Builder()
                .applianceId("fridge-1")
                .timestamp(TIMESTAMP)
                .build());
    }

    @Test
    void rejectsNonFiniteMeasurements() {
        assertThrows(IllegalArgumentException.class, () -> new SensorReading.Builder()
                .applianceId("fridge-1").timestamp(TIMESTAMP).temperature(Double.NaN).build());
        assertThrows(IllegalArgumentException.class, () -> new SensorReading.Builder()
                .applianceId("fridge-1").timestamp(TIMESTAMP).powerUsage(Double.POSITIVE_INFINITY).build());
    }
}
