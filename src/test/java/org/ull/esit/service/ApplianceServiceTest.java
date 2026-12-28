package org.ull.esit.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceSnapshot;
import org.ull.esit.model.SensorReading;
import org.ull.esit.observer.ApplianceEvent;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.repository.SqliteApplianceRepository;
import org.ull.esit.repository.SqliteDatabase;
import org.ull.esit.repository.SqliteTaskRepository;
import org.ull.esit.repository.SqliteTelemetryRepository;
import org.ull.esit.support.MutableClock;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies registration, telemetry ingestion, snapshots and observer notifications in
 * {@link ApplianceService}.
 */
class ApplianceServiceTest {

    private SqliteDatabase database;
    private MutableClock clock;
    private ApplianceService service;
    private List<ApplianceEvent> events;

    @BeforeEach
    void setUp() {
        database = new SqliteDatabase(Path.of(":memory:"));
        SqliteApplianceRepository appliances = new SqliteApplianceRepository(database);
        SqliteTelemetryRepository telemetry = new SqliteTelemetryRepository(database);
        SqliteTaskRepository tasks = new SqliteTaskRepository(database);
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        RetentionService retentionService = new RetentionService(
                telemetry, appliances, tasks, database, clock);
        ApplianceEventPublisher publisher = new ApplianceEventPublisher();
        events = new ArrayList<>();
        publisher.register(events::add);
        service = new ApplianceService(
                appliances, telemetry, publisher, database, retentionService, clock);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void registersAppliance() {
        Appliance appliance = appliance("fridge-1");
        assertEquals(appliance, service.registerAppliance(appliance));
        assertTrue(service.getAppliance("fridge-1").isPresent());
    }

    @Test
    void rejectsDuplicateAppliance() {
        service.registerAppliance(appliance("fridge-1"));
        assertThrows(ApplianceAlreadyExistsException.class,
                () -> service.registerAppliance(appliance("fridge-1")));
    }

    @Test
    void ingestsReadingStoresLatestValueAndNotifiesObservers() {
        Appliance appliance = appliance("fridge-1");
        service.registerAppliance(appliance);
        SensorReading reading = reading("fridge-1", Instant.parse("2026-01-01T10:00:00Z"), 4.5);

        service.ingestReading("fridge-1", reading);

        ApplianceSnapshot snapshot = service.getAppliance("fridge-1").orElseThrow();
        assertEquals(appliance, snapshot.appliance());
        assertEquals(reading, snapshot.latestReading());
        assertEquals(List.of(new ApplianceEvent(appliance, reading)), events);
    }

    @Test
    void returnsAppliancesSortedByIdWithLatestReadings() {
        service.registerAppliance(appliance("oven-1"));
        service.registerAppliance(appliance("fridge-1"));
        SensorReading reading = reading("fridge-1", Instant.parse("2026-01-01T10:00:00Z"), 4.5);
        service.ingestReading("fridge-1", reading);

        List<ApplianceSnapshot> snapshots = service.listAppliances();

        assertEquals(List.of("fridge-1", "oven-1"),
                snapshots.stream().map(snapshot -> snapshot.appliance().id()).toList());
        assertEquals(reading, snapshots.getFirst().latestReading());
        assertNull(snapshots.getLast().latestReading());
    }

    @Test
    void rejectsReadingForUnknownAppliance() {
        SensorReading reading = reading("unknown", Instant.parse("2026-01-01T10:00:00Z"), 4.5);
        assertThrows(ApplianceNotFoundException.class, () -> service.ingestReading("unknown", reading));
    }

    @Test
    void rejectsReadingWhoseApplianceIdDoesNotMatch() {
        service.registerAppliance(appliance("fridge-1"));
        SensorReading reading = reading("oven-1", Instant.parse("2026-01-01T10:00:00Z"), 4.5);
        assertThrows(IllegalArgumentException.class, () -> service.ingestReading("fridge-1", reading));
        assertTrue(events.isEmpty());
    }

    @Test
    void getUnknownApplianceReturnsEmpty() {
        assertTrue(service.getAppliance("unknown").isEmpty());
    }

    @Test
    void returnsTelemetryHistoryInIngestionOrder() {
        service.registerAppliance(appliance("fridge-1"));
        SensorReading first = reading("fridge-1", Instant.parse("2026-01-01T10:00:00Z"), 4.5);
        SensorReading second = reading("fridge-1", Instant.parse("2026-01-01T10:05:00Z"), 4.0);

        service.ingestReading("fridge-1", first);
        service.ingestReading("fridge-1", second);

        assertEquals(List.of(first, second), service.listTelemetry("fridge-1"));
    }

    @Test
    void rejectsTelemetryHistoryForUnknownAppliance() {
        assertThrows(ApplianceNotFoundException.class, () -> service.listTelemetry("unknown"));
    }

    private static Appliance appliance(String id) {
        return new Appliance.Builder()
                .id(id)
                .name("Appliance " + id)
                .type("test")
                .build();
    }

    private static SensorReading reading(String applianceId, Instant timestamp, double temperature) {
        return new SensorReading.Builder()
                .applianceId(applianceId)
                .timestamp(timestamp)
                .temperature(temperature)
                .build();
    }
}
