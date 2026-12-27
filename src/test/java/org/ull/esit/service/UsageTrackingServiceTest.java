package org.ull.esit.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.SensorReading;
import org.ull.esit.model.UsageSessionSummary;
import org.ull.esit.model.UsageTrackingState;
import org.ull.esit.observer.ApplianceEvent;
import org.ull.esit.observer.InMemoryTelemetryStore;
import org.ull.esit.repository.InMemoryApplianceRepository;
import org.ull.esit.repository.InMemoryUsageSessionRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies tracking session lifecycle, capability checks and telemetry summaries.
 */
class UsageTrackingServiceTest {

    private MutableClock clock;
    private InMemoryTelemetryStore telemetryStore;
    private UsageTrackingService service;

    @BeforeEach
    void setUp() {
        InMemoryApplianceRepository appliances = new InMemoryApplianceRepository();
        telemetryStore = new InMemoryTelemetryStore();
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        service = new UsageTrackingService(
                appliances, telemetryStore, new InMemoryUsageSessionRepository(), clock);
        appliances.add(new Appliance.Builder()
                .id("fridge-1")
                .name("Fridge")
                .type("refrigerator")
                .addCapability(ApplianceCapability.USAGE_TRACKING)
                .build());
        appliances.add(new Appliance.Builder()
                .id("plain-1")
                .name("Plain")
                .type("other")
                .build());
    }

    @Test
    void tracksDurationAndTemperatureStatistics() {
        UsageSessionSummary started = service.startTracking("fridge-1");
        assertTrue(started.active());
        assertEquals(0, started.durationSeconds());
        assertEquals(0, started.readingCount());
        assertNull(started.currentTemperature());

        addReading("fridge-1", clock.instant().plusSeconds(10), 4.0);
        addReading("fridge-1", clock.instant().plusSeconds(20), 6.0);
        addReading("fridge-1", clock.instant().plusSeconds(30), 5.0);
        clock.advanceSeconds(35);

        UsageTrackingState activeState = service.getTracking("fridge-1");
        UsageSessionSummary active = activeState.active();
        assertNotNull(active);
        assertEquals(35, active.durationSeconds());
        assertEquals(3, active.readingCount());
        assertEquals(5.0, active.currentTemperature());
        assertEquals(4.0, active.minimumTemperature());
        assertEquals(6.0, active.maximumTemperature());
        assertEquals(5.0, active.averageTemperature());
        assertTrue(activeState.completed().isEmpty());

        clock.advanceSeconds(5);
        UsageSessionSummary stopped = service.stopTracking("fridge-1");
        assertFalse(stopped.active());
        assertEquals(40, stopped.durationSeconds());
        assertEquals(started.id(), stopped.id());
        assertNotNull(stopped.endedAt());

        UsageTrackingState completedState = service.getTracking("fridge-1");
        assertNull(completedState.active());
        assertEquals(1, completedState.completed().size());
        assertEquals(stopped.id(), completedState.completed().getFirst().id());
    }

    @Test
    void retainsCompletedSessionsNewestFirst() {
        UsageSessionSummary first = service.startTracking("fridge-1");
        clock.advanceSeconds(10);
        service.stopTracking("fridge-1");
        clock.advanceSeconds(5);
        UsageSessionSummary second = service.startTracking("fridge-1");
        clock.advanceSeconds(20);

        UsageTrackingState state = service.getTracking("fridge-1");
        assertEquals(second.id(), state.active().id());
        assertEquals(1, state.completed().size());
        assertEquals(first.id(), state.completed().getFirst().id());
    }

    @Test
    void rejectsConflictsUnsupportedCapabilitiesAndUnknownAppliances() {
        service.startTracking("fridge-1");
        assertThrows(TrackingConflictException.class, () -> service.startTracking("fridge-1"));
        service.stopTracking("fridge-1");
        assertThrows(TrackingConflictException.class, () -> service.stopTracking("fridge-1"));
        assertThrows(UnsupportedCapabilityException.class, () -> service.startTracking("plain-1"));
        assertThrows(ApplianceNotFoundException.class, () -> service.getTracking("missing"));
        assertThrows(ApplianceNotFoundException.class, () -> service.startTracking("missing"));
    }

    private void addReading(String applianceId, Instant timestamp, double temperature) {
        SensorReading reading = new SensorReading.Builder()
                .applianceId(applianceId)
                .timestamp(timestamp)
                .temperature(temperature)
                .build();
        telemetryStore.onApplianceUpdated(new ApplianceEvent(
                new Appliance.Builder()
                        .id(applianceId)
                        .name("Fridge")
                        .type("refrigerator")
                        .build(),
                reading));
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advanceSeconds(long seconds) {
            instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
