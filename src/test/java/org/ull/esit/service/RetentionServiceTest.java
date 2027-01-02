package org.ull.esit.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.ApplianceTask;
import org.ull.esit.model.SensorReading;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.repository.SqliteApplianceRepository;
import org.ull.esit.repository.SqliteDatabase;
import org.ull.esit.repository.SqliteTaskRepository;
import org.ull.esit.repository.SqliteTelemetryRepository;
import org.ull.esit.support.MutableClock;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies 24-hour retention for telemetry, latest readings and finished tasks using an
 * injected clock.
 */
class RetentionServiceTest {

    private SqliteDatabase database;
    private MutableClock clock;
    private SqliteApplianceRepository appliances;
    private SqliteTelemetryRepository telemetry;
    private SqliteTaskRepository tasks;
    private RetentionService retentionService;

    @BeforeEach
    void setUp() {
        database = new SqliteDatabase(Path.of(":memory:"));
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        appliances = new SqliteApplianceRepository(database);
        telemetry = new SqliteTelemetryRepository(database);
        tasks = new SqliteTaskRepository(database);
        retentionService = new RetentionService(telemetry, appliances, tasks, database, clock);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void purgeRemovesExpiredTelemetryLatestReadingsAndFinishedTasks() {
        register("fridge-1");
        register("oven-1");
        Instant start = clock.instant();

        SensorReading oldDeviceReading = reading(
                "fridge-1", Instant.parse("2025-01-01T00:00:00Z"), 4.0);
        telemetry.append("fridge-1", oldDeviceReading, start);
        appliances.saveLatestReading("fridge-1", oldDeviceReading, start);
        tasks.save(new ApplianceTask(
                "finished-1", "fridge-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null),
                TaskStatus.COMPLETED, start, start, start, null));
        tasks.save(new ApplianceTask(
                "active-1", "fridge-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null),
                TaskStatus.RUNNING, start, start, null, null));

        clock.advance(Duration.ofHours(20));
        SensorReading recentReading = reading("oven-1", clock.instant(), 180.0);
        telemetry.append("oven-1", recentReading, clock.instant());
        appliances.saveLatestReading("oven-1", recentReading, clock.instant());

        clock.advance(Duration.ofHours(4));
        PurgeResult atBoundary = retentionService.purgeExpired();
        assertEquals(new PurgeResult(0, 0, 0), atBoundary);

        clock.advanceSeconds(1);
        PurgeResult afterBoundary = retentionService.purgeExpired();
        assertEquals(new PurgeResult(1, 1, 1), afterBoundary);

        assertTrue(telemetry.findByAppliance("fridge-1").isEmpty());
        assertTrue(appliances.findLatestReading("fridge-1").isEmpty());
        assertEquals(List.of(recentReading), telemetry.findByAppliance("oven-1"));
        assertEquals(recentReading, appliances.findLatestReading("oven-1").orElseThrow());
        assertEquals(List.of("active-1"),
                tasks.findByAppliance("fridge-1").stream().map(ApplianceTask::id).toList());
    }

    @Test
    void finishedTaskRetentionIsMeasuredFromCompletionInstant() {
        register("fridge-1");
        Instant createdAt = clock.instant();
        clock.advance(Duration.ofHours(23));
        Instant completedAt = clock.instant();
        tasks.save(new ApplianceTask(
                "finished-1", "fridge-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null),
                TaskStatus.COMPLETED, createdAt, createdAt, completedAt, null));

        clock.advance(Duration.ofHours(1).plusSeconds(1));
        assertEquals(new PurgeResult(0, 0, 0), retentionService.purgeExpired());
        assertEquals(1, tasks.findByAppliance("fridge-1").size());

        clock.advance(Duration.ofHours(23));
        assertEquals(new PurgeResult(0, 0, 1), retentionService.purgeExpired());
        assertTrue(tasks.findByAppliance("fridge-1").isEmpty());
    }

    @Test
    void applianceOperationsPurgeExpiredTelemetryWithoutWaitingForScheduler() {
        ApplianceService applianceService = applianceService();
        register("fridge-1");
        SensorReading reading = reading("fridge-1", clock.instant(), 4.0);
        applianceService.ingestReading("fridge-1", reading);
        clock.advance(Duration.ofHours(24).plusSeconds(1));

        assertTrue(applianceService.listTelemetry("fridge-1").isEmpty());
        assertNull(applianceService.getAppliance("fridge-1").orElseThrow().latestReading());
    }

    @Test
    void taskOperationsPurgeExpiredFinishedTasksWithoutWaitingForScheduler() {
        TaskService taskService = new TaskService(
                appliances, tasks, database, retentionService, clock);
        register("stove-1", ApplianceCapability.START_AT_LEVEL);
        var created = taskService.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        taskService.transitionTask(
                "stove-1", created.task().id(), TaskStatus.RUNNING, null);
        taskService.transitionTask(
                "stove-1", created.task().id(), TaskStatus.COMPLETED, null);
        clock.advance(Duration.ofHours(24).plusSeconds(1));

        assertTrue(taskService.listTasks("stove-1").isEmpty());
    }

    private ApplianceService applianceService() {
        return new ApplianceService(
                appliances, telemetry, new ApplianceEventPublisher(), database,
                retentionService, clock);
    }

    private void register(String id, ApplianceCapability... capabilities) {
        Appliance.Builder builder = new Appliance.Builder()
                .id(id)
                .name(id)
                .type("test");
        for (ApplianceCapability capability : capabilities) {
            builder.addCapability(capability);
        }
        appliances.add(builder.build());
    }

    private static SensorReading reading(String applianceId, Instant timestamp, double temperature) {
        return new SensorReading.Builder()
                .applianceId(applianceId)
                .timestamp(timestamp)
                .temperature(temperature)
                .build();
    }
}
