package org.ull.esit.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.SensorReading;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;
import org.ull.esit.model.UsageTrackingState;
import org.ull.esit.observer.ApplianceEventPublisher;
import org.ull.esit.repository.SqliteApplianceRepository;
import org.ull.esit.repository.SqliteDatabase;
import org.ull.esit.repository.SqliteTaskRepository;
import org.ull.esit.repository.SqliteTelemetryRepository;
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
 * Verifies default flush preservation rules, full-reset conflict protection and record
 * removal counts.
 */
class MaintenanceServiceTest {

    private SqliteDatabase database;
    private MutableClock clock;
    private SqliteApplianceRepository appliances;
    private SqliteTelemetryRepository telemetry;
    private SqliteUsageSessionRepository sessions;
    private SqliteTaskRepository tasks;
    private ApplianceService applianceService;
    private UsageTrackingService trackingService;
    private TaskService taskService;
    private MaintenanceService maintenanceService;

    @BeforeEach
    void setUp() {
        database = new SqliteDatabase(Path.of(":memory:"));
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        appliances = new SqliteApplianceRepository(database);
        telemetry = new SqliteTelemetryRepository(database);
        sessions = new SqliteUsageSessionRepository(database);
        tasks = new SqliteTaskRepository(database);
        RetentionService retentionService = new RetentionService(
                telemetry, appliances, tasks, database, clock);
        ApplianceEventPublisher publisher = new ApplianceEventPublisher();
        applianceService = new ApplianceService(
                appliances, telemetry, publisher, database, retentionService, clock);
        trackingService = new UsageTrackingService(appliances, sessions, database, clock);
        publisher.register(trackingService);
        taskService = new TaskService(appliances, tasks, database, retentionService, clock);
        maintenanceService = new MaintenanceService(
                appliances, telemetry, sessions, tasks, database);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void defaultFlushClearsTransientDataWhilePreservingAppliancesActiveStateAndStats() {
        registerTrackableStove();
        trackingService.startTracking("stove-1");
        ingestReading("stove-1", 4.0);
        clock.advanceSeconds(10);
        trackingService.stopTracking("stove-1");

        trackingService.startTracking("stove-1");
        clock.advanceSeconds(10);
        ingestReading("stove-1", 6.0);

        var completedTask = taskService.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        taskService.transitionTask(
                "stove-1", completedTask.task().id(), TaskStatus.RUNNING, null);
        taskService.transitionTask(
                "stove-1", completedTask.task().id(), TaskStatus.COMPLETED, null);
        var scheduledTask = taskService.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(15, 3, null, null, null));

        FlushResult result = maintenanceService.flush(false);

        assertEquals(new FlushResult(false, 0, 1, 2, 1, 1), result);
        assertTrue(appliances.findById("stove-1").isPresent());
        assertTrue(appliances.findLatestReading("stove-1").isEmpty());
        assertTrue(telemetry.findByAppliance("stove-1").isEmpty());

        UsageTrackingState tracking = trackingService.getTracking("stove-1");
        assertNotNull(tracking.active());
        assertEquals(1, tracking.active().readingCount());
        assertEquals(6.0, tracking.active().currentTemperature());
        assertEquals(6.0, tracking.active().averageTemperature());
        assertTrue(tracking.completed().isEmpty());
        assertEquals(1, sessions.findByAppliance("stove-1").size());

        List<String> remainingTaskIds = taskService.listTasks("stove-1").stream()
                .map(view -> view.task().id())
                .toList();
        assertEquals(List.of(scheduledTask.task().id()), remainingTaskIds);
        assertEquals(TaskStatus.SCHEDULED,
                taskService.listTasks("stove-1").getFirst().task().status());
    }

    @Test
    void fullResetIsRejectedWhileActiveTrackingOrUnfinishedTaskExists() {
        registerTrackableStove();
        trackingService.startTracking("stove-1");
        var scheduledTask = taskService.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));

        assertThrows(FlushConflictException.class, () -> maintenanceService.flush(true));
        assertTrue(appliances.findById("stove-1").isPresent());
        assertEquals(1, sessions.findByAppliance("stove-1").size());
        assertEquals(1, tasks.findByAppliance("stove-1").size());

        trackingService.stopTracking("stove-1");
        assertThrows(FlushConflictException.class, () -> maintenanceService.flush(true));
        assertEquals(1, sessions.findByAppliance("stove-1").size());
        assertEquals(1, tasks.findByAppliance("stove-1").size());

        taskService.cancelTask("stove-1", scheduledTask.task().id());
        trackingService.startTracking("stove-1");
        ingestReading("stove-1", 5.0);
        assertThrows(FlushConflictException.class, () -> maintenanceService.flush(true));
        assertEquals(2, sessions.findByAppliance("stove-1").size());
        assertEquals(1, tasks.findByAppliance("stove-1").size());
        assertNotNull(trackingService.getTracking("stove-1").active());

        trackingService.stopTracking("stove-1");
        FlushResult result = maintenanceService.flush(true);

        assertTrue(result.fullReset());
        assertEquals(1, result.appliancesRemoved());
        assertEquals(1, result.latestReadingsRemoved());
        assertEquals(1, result.telemetryReadingsRemoved());
        assertEquals(2, result.trackingSessionsRemoved());
        assertEquals(1, result.tasksRemoved());
        assertTrue(appliances.findAll().isEmpty());
        assertTrue(telemetry.findByAppliance("stove-1").isEmpty());
        assertTrue(sessions.findByAppliance("stove-1").isEmpty());
        assertTrue(tasks.findByAppliance("stove-1").isEmpty());
        assertFalse(applianceService.listAppliances().iterator().hasNext());
        assertNull(appliances.findLatestReading("stove-1").orElse(null));
    }

    private void registerTrackableStove() {
        applianceService.registerAppliance(new Appliance.Builder()
                .id("stove-1")
                .name("Stove")
                .type("stove")
                .addCapability(ApplianceCapability.USAGE_TRACKING)
                .addCapability(ApplianceCapability.START_AT_LEVEL)
                .build());
    }

    private void ingestReading(String applianceId, double temperature) {
        SensorReading reading = new SensorReading.Builder()
                .applianceId(applianceId)
                .timestamp(clock.instant())
                .temperature(temperature)
                .build();
        applianceService.ingestReading(applianceId, reading);
    }
}
