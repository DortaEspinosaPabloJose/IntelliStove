package org.ull.esit.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.OperatingState;
import org.ull.esit.model.ScheduledTask;
import org.ull.esit.model.SensorReading;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;
import org.ull.esit.model.UsageSession;
import org.ull.esit.repository.SqliteApplianceRepository;
import org.ull.esit.repository.SqliteDatabase;
import org.ull.esit.repository.SqliteTaskRepository;
import org.ull.esit.repository.SqliteTelemetryRepository;
import org.ull.esit.repository.SqliteUsageSessionRepository;
import org.ull.esit.support.MutableClock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that appliances, telemetry, tracking statistics, tasks and FIFO queue order
 * survive closing and reopening a file-backed SQLite database.
 */
class SqlitePersistenceTest {

    @Test
    void persistsAllServerStateAndQueueOrderAcrossRestart(@TempDir Path tempDir) {
        Path databasePath = tempDir.resolve("nested").resolve("data").resolve("intellistove.db");
        Instant start = Instant.parse("2026-01-01T10:00:00Z");
        MutableClock clock = new MutableClock(start);
        Appliance appliance = new Appliance.Builder()
                .id("fridge-1")
                .name("Kitchen fridge")
                .type("refrigerator")
                .manufacturer("Acme")
                .model("Cool-100")
                .networkAddress("192.168.1.10")
                .addSensor("temperature")
                .addSensor("power")
                .addCapability(ApplianceCapability.USAGE_TRACKING)
                .addCapability(ApplianceCapability.START_AT_LEVEL)
                .build();
        SensorReading firstReading = new SensorReading.Builder()
                .applianceId("fridge-1")
                .timestamp(start)
                .temperature(4.0)
                .build();
        SensorReading secondReading = new SensorReading.Builder()
                .applianceId("fridge-1")
                .timestamp(start.plusSeconds(10))
                .temperature(5.0)
                .powerUsage(120.0)
                .operatingState(OperatingState.ON)
                .build();
        UsageSession completedSession = new UsageSession(
                "session-1", "fridge-1", start, start.plusSeconds(60),
                3, 2, 5.0, 4.0, 6.0, 10.0);
        UsageSession activeSession = new UsageSession(
                "session-2", "fridge-1", start.plusSeconds(70), null,
                1, 1, 6.5, 6.5, 6.5, 6.5);
        String runningTaskId;
        String scheduledTaskId;

        try (SqliteDatabase database = new SqliteDatabase(databasePath)) {
            SqliteApplianceRepository appliances = new SqliteApplianceRepository(database);
            SqliteTelemetryRepository telemetry = new SqliteTelemetryRepository(database);
            SqliteUsageSessionRepository sessions = new SqliteUsageSessionRepository(database);
            SqliteTaskRepository tasks = new SqliteTaskRepository(database);
            RetentionService retention = new RetentionService(
                    telemetry, appliances, tasks, database, clock);
            TaskService taskService = new TaskService(
                    appliances, tasks, database, retention, clock);

            assertTrue(appliances.add(appliance));
            telemetry.append("fridge-1", firstReading, start);
            telemetry.append("fridge-1", secondReading, start.plusSeconds(10));
            appliances.saveLatestReading("fridge-1", secondReading, start.plusSeconds(10));
            sessions.save(completedSession);
            sessions.save(activeSession);

            ScheduledTask firstTask = taskService.createTask(
                    "fridge-1", TaskType.START_AT_LEVEL,
                    new TaskParameters(30, 4, null, null, null));
            clock.advanceSeconds(5);
            ScheduledTask secondTask = taskService.createTask(
                    "fridge-1", TaskType.START_AT_LEVEL,
                    new TaskParameters(10, 2, null, null, null));
            clock.advanceSeconds(5);
            ScheduledTask running = taskService.transitionTask(
                    "fridge-1", firstTask.task().id(), TaskStatus.RUNNING, null);
            runningTaskId = running.task().id();
            scheduledTaskId = secondTask.task().id();
        }

        assertTrue(Files.exists(databasePath));
        assertNotNull(databasePath.getParent());
        assertTrue(Files.isDirectory(databasePath.getParent()));

        MutableClock reopenedClock = new MutableClock(start.plusSeconds(10));
        try (SqliteDatabase database = new SqliteDatabase(databasePath)) {
            SqliteApplianceRepository appliances = new SqliteApplianceRepository(database);
            SqliteTelemetryRepository telemetry = new SqliteTelemetryRepository(database);
            SqliteUsageSessionRepository sessions = new SqliteUsageSessionRepository(database);
            SqliteTaskRepository tasks = new SqliteTaskRepository(database);
            RetentionService retention = new RetentionService(
                    telemetry, appliances, tasks, database, reopenedClock);
            TaskService taskService = new TaskService(
                    appliances, tasks, database, retention, reopenedClock);

            Appliance reloaded = appliances.findById("fridge-1").orElseThrow();
            assertEquals(appliance, reloaded);
            assertEquals(List.of("temperature", "power"), List.copyOf(reloaded.sensors()));
            assertEquals(
                    List.of(ApplianceCapability.USAGE_TRACKING, ApplianceCapability.START_AT_LEVEL),
                    List.copyOf(reloaded.capabilities()));
            assertEquals(secondReading, appliances.findLatestReading("fridge-1").orElseThrow());
            assertEquals(List.of(firstReading, secondReading),
                    telemetry.findByAppliance("fridge-1"));
            assertEquals(List.of(completedSession, activeSession),
                    sessions.findByAppliance("fridge-1"));
            assertEquals(activeSession,
                    sessions.findActiveByAppliance("fridge-1").orElseThrow());

            List<ScheduledTask> tasksAfterRestart = taskService.listTasks("fridge-1");
            assertEquals(List.of(runningTaskId, scheduledTaskId),
                    tasksAfterRestart.stream().map(view -> view.task().id()).toList());
            assertEquals(TaskStatus.RUNNING, tasksAfterRestart.get(0).task().status());
            assertEquals(start.plusSeconds(10), tasksAfterRestart.get(0).task().startedAt());
            assertEquals(1, tasksAfterRestart.get(0).queuePosition());
            assertEquals(TaskStatus.SCHEDULED, tasksAfterRestart.get(1).task().status());
            assertEquals(2, tasksAfterRestart.get(1).queuePosition());
            assertEquals(tasksAfterRestart.get(0).scheduledEndAt(),
                    tasksAfterRestart.get(1).scheduledStartAt());

            ScheduledTask appended = taskService.createTask(
                    "fridge-1", TaskType.START_AT_LEVEL,
                    new TaskParameters(5, 1, null, null, null));
            assertEquals(List.of(runningTaskId, scheduledTaskId, appended.task().id()),
                    taskService.listTasks("fridge-1").stream()
                            .map(view -> view.task().id())
                            .toList());

            reopenedClock.advance(Duration.ofHours(25));
            PurgeResult purge = retention.purgeExpired();
            assertEquals(new PurgeResult(2, 1, 0), purge);
            assertTrue(telemetry.findByAppliance("fridge-1").isEmpty());
            assertTrue(appliances.findLatestReading("fridge-1").isEmpty());
            assertEquals(3, tasks.findByAppliance("fridge-1").size());
            assertEquals(2, sessions.findByAppliance("fridge-1").size());
        }
    }
}
