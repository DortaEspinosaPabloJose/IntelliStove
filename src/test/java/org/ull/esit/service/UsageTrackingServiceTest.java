package org.ull.esit.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.SensorReading;
import org.ull.esit.model.UsageSession;
import org.ull.esit.model.UsageSessionSummary;
import org.ull.esit.model.UsageTrackingState;
import org.ull.esit.observer.ApplianceEvent;
import org.ull.esit.repository.SqliteApplianceRepository;
import org.ull.esit.repository.SqliteDatabase;
import org.ull.esit.repository.SqliteUsageSessionRepository;
import org.ull.esit.support.MutableClock;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies tracking session lifecycle, capability checks, three-session retention and
 * persisted telemetry summaries.
 */
class UsageTrackingServiceTest {

    private SqliteDatabase database;
    private SqliteUsageSessionRepository sessions;
    private MutableClock clock;
    private UsageTrackingService service;
    private Appliance fridge;

    @BeforeEach
    void setUp() {
        database = new SqliteDatabase(Path.of(":memory:"));
        SqliteApplianceRepository appliances = new SqliteApplianceRepository(database);
        sessions = new SqliteUsageSessionRepository(database);
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        service = new UsageTrackingService(appliances, sessions, database, clock);
        fridge = new Appliance.Builder()
                .id("fridge-1")
                .name("Fridge")
                .type("refrigerator")
                .addCapability(ApplianceCapability.USAGE_TRACKING)
                .build();
        appliances.add(fridge);
        appliances.add(new Appliance.Builder()
                .id("plain-1")
                .name("Plain")
                .type("other")
                .build());
    }

    @AfterEach
    void tearDown() {
        database.close();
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
        assertEquals(3, completedState.completed().getFirst().readingCount());
        assertEquals(5.0, completedState.completed().getFirst().averageTemperature());
    }

    @Test
    void retainsAtMostThreeSessionsNewestFirstAndEvictsOldestCompleted() {
        UsageSessionSummary first = completedSession();
        UsageSessionSummary second = completedSession();
        UsageSessionSummary third = completedSession();

        UsageSessionSummary fourth = service.startTracking("fridge-1");

        UsageTrackingState state = service.getTracking("fridge-1");
        assertEquals(fourth.id(), state.active().id());
        assertEquals(List.of(third.id(), second.id()),
                state.completed().stream().map(UsageSessionSummary::id).toList());
        assertFalse(state.completed().stream().anyMatch(session -> session.id().equals(first.id())));
        assertEquals(3, sessions.findByAppliance("fridge-1").size());
    }

    @Test
    void evictsOldestCompletedSessionsWhenPreExistingDataExceedsLimit() {
        Instant base = clock.instant();
        for (int index = 0; index < 5; index++) {
            sessions.save(new UsageSession(
                    "legacy-" + index,
                    "fridge-1",
                    base.plusSeconds(index),
                    base.plusSeconds(index + 1)));
        }

        UsageSessionSummary active = service.startTracking("fridge-1");

        List<UsageSession> stored = sessions.findByAppliance("fridge-1");
        assertEquals(3, stored.size());
        assertEquals(List.of(active.id(), "legacy-3", "legacy-4"),
                stored.stream().map(UsageSession::id).toList());
        assertTrue(stored.stream().anyMatch(session -> session.id().equals(active.id())));
    }

    @Test
    void rejectsConflictsUnsupportedCapabilitiesAndUnknownAppliances() {
        UsageSessionSummary active = service.startTracking("fridge-1");
        assertThrows(TrackingConflictException.class, () -> service.startTracking("fridge-1"));
        assertEquals(1, sessions.findByAppliance("fridge-1").size());
        assertTrue(sessions.findActiveByAppliance("fridge-1").isPresent());
        assertNotNull(active.id());

        service.stopTracking("fridge-1");
        assertThrows(TrackingConflictException.class, () -> service.stopTracking("fridge-1"));
        assertThrows(UnsupportedCapabilityException.class, () -> service.startTracking("plain-1"));
        assertThrows(ApplianceNotFoundException.class, () -> service.getTracking("missing"));
        assertThrows(ApplianceNotFoundException.class, () -> service.startTracking("missing"));
    }

    private UsageSessionSummary completedSession() {
        UsageSessionSummary started = service.startTracking("fridge-1");
        clock.advanceSeconds(10);
        UsageSessionSummary stopped = service.stopTracking("fridge-1");
        assertEquals(started.id(), stopped.id());
        clock.advanceSeconds(1);
        return stopped;
    }

    private void addReading(String applianceId, Instant timestamp, double temperature) {
        SensorReading reading = new SensorReading.Builder()
                .applianceId(applianceId)
                .timestamp(timestamp)
                .temperature(temperature)
                .build();
        service.onApplianceUpdated(new ApplianceEvent(fridge, reading));
    }
}
