package org.ull.esit.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.ApplianceTask;
import org.ull.esit.model.ScheduledTask;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies capability-checked task creation, FIFO queue ordering, queue metadata and
 * lifecycle transitions.
 */
class TaskServiceTest {

    private SqliteDatabase database;
    private MutableClock clock;
    private TaskService service;

    @BeforeEach
    void setUp() {
        database = new SqliteDatabase(Path.of(":memory:"));
        SqliteApplianceRepository appliances = new SqliteApplianceRepository(database);
        SqliteTaskRepository tasks = new SqliteTaskRepository(database);
        SqliteTelemetryRepository telemetry = new SqliteTelemetryRepository(database);
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        RetentionService retentionService = new RetentionService(
                telemetry, appliances, tasks, database, clock);
        service = new TaskService(appliances, tasks, database, retentionService, clock);
        appliances.add(new Appliance.Builder()
                .id("stove-1")
                .name("Stove")
                .type("stove")
                .addCapability(ApplianceCapability.START_AT_LEVEL)
                .addCapability(ApplianceCapability.PREHEAT)
                .addCapability(ApplianceCapability.DELAYED_START)
                .build());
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
    void createsScheduledTaskWithQueuePositionAndScheduleEstimate() {
        ScheduledTask first = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        ApplianceTask firstTask = first.task();

        assertEquals("stove-1", firstTask.applianceId());
        assertEquals(TaskType.START_AT_LEVEL, firstTask.type());
        assertEquals(TaskStatus.SCHEDULED, firstTask.status());
        assertNull(firstTask.startedAt());
        assertNull(firstTask.completedAt());
        assertEquals(Instant.parse("2026-01-01T10:00:00Z"), firstTask.createdAt());
        assertEquals(1, first.queuePosition());
        assertEquals(clock.instant(), first.scheduledStartAt());
        assertEquals(clock.instant().plus(Duration.ofMinutes(30)), first.scheduledEndAt());

        clock.advanceSeconds(5);
        ScheduledTask second = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(10, 2, null, null, null));

        List<ScheduledTask> listed = service.listTasks("stove-1");
        assertEquals(List.of(firstTask.id(), second.task().id()),
                listed.stream().map(view -> view.task().id()).toList());
        assertEquals(1, listed.get(0).queuePosition());
        assertEquals(2, listed.get(1).queuePosition());
        assertEquals(clock.instant(), listed.get(0).scheduledStartAt());
        assertEquals(clock.instant().plus(Duration.ofMinutes(30)), listed.get(0).scheduledEndAt());
        assertEquals(listed.get(0).scheduledEndAt(), listed.get(1).scheduledStartAt());
        assertEquals(listed.get(1).scheduledStartAt().plus(Duration.ofMinutes(10)),
                listed.get(1).scheduledEndAt());
    }

    @Test
    void allowsMultipleSupportedTasksButOnlyQueueHeadMayStartAndOneRunsAtATime() {
        ScheduledTask first = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        clock.advanceSeconds(5);
        ScheduledTask second = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(10, 2, null, null, null));

        InvalidTaskTransitionException notHead = assertThrows(
                InvalidTaskTransitionException.class,
                () -> service.transitionTask(
                        "stove-1", second.task().id(), TaskStatus.RUNNING, null));
        assertTrue(notHead.getMessage().contains("head"));

        clock.advanceSeconds(5);
        ScheduledTask runningFirst = service.transitionTask(
                "stove-1", first.task().id(), TaskStatus.RUNNING, null);
        assertEquals(TaskStatus.RUNNING, runningFirst.task().status());
        assertEquals(clock.instant(), runningFirst.task().startedAt());
        assertEquals(1, runningFirst.queuePosition());
        assertEquals(clock.instant(), runningFirst.scheduledStartAt());
        assertEquals(clock.instant().plus(Duration.ofMinutes(30)), runningFirst.scheduledEndAt());

        List<ScheduledTask> whileRunning = service.listTasks("stove-1");
        assertEquals(2, whileRunning.get(1).queuePosition());
        assertEquals(runningFirst.scheduledEndAt(), whileRunning.get(1).scheduledStartAt());
        assertEquals(runningFirst.scheduledEndAt().plus(Duration.ofMinutes(10)),
                whileRunning.get(1).scheduledEndAt());

        InvalidTaskTransitionException anotherRunning = assertThrows(
                InvalidTaskTransitionException.class,
                () -> service.transitionTask(
                        "stove-1", second.task().id(), TaskStatus.RUNNING, null));
        assertTrue(anotherRunning.getMessage().contains("already running"));

        clock.advanceSeconds(10);
        service.transitionTask("stove-1", first.task().id(), TaskStatus.COMPLETED, null);
        ScheduledTask runningSecond = service.transitionTask(
                "stove-1", second.task().id(), TaskStatus.RUNNING, null);
        assertEquals(TaskStatus.RUNNING, runningSecond.task().status());
        assertEquals(1, runningSecond.queuePosition());
    }

    @Test
    void reportsUnknownScheduleBehindPreheatAndIncludesDelayInDelayedStartDuration() {
        clock.advanceSeconds(7);
        ScheduledTask delayed = service.createTask("stove-1", TaskType.DELAYED_START,
                new TaskParameters(15, null, null, null, 5));
        ScheduledTask preheat = service.createTask("stove-1", TaskType.PREHEAT,
                new TaskParameters(null, null, 180.0, null, null));
        ScheduledTask behind = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(10, 2, null, null, null));

        List<ScheduledTask> listed = service.listTasks("stove-1");
        assertEquals(delayed.task().id(), listed.get(0).task().id());
        assertEquals(1, listed.get(0).queuePosition());
        assertEquals(clock.instant(), listed.get(0).scheduledStartAt());
        assertEquals(clock.instant().plus(Duration.ofMinutes(20)),
                listed.get(0).scheduledEndAt());

        assertEquals(preheat.task().id(), listed.get(1).task().id());
        assertEquals(2, listed.get(1).queuePosition());
        assertEquals(listed.get(0).scheduledEndAt(), listed.get(1).scheduledStartAt());
        assertNull(listed.get(1).scheduledEndAt());

        assertEquals(behind.task().id(), listed.get(2).task().id());
        assertEquals(3, listed.get(2).queuePosition());
        assertNull(listed.get(2).scheduledStartAt());
        assertNull(listed.get(2).scheduledEndAt());
    }

    @Test
    void transitionsTaskThroughRunningAndCompleted() {
        ScheduledTask created = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        String taskId = created.task().id();
        clock.advanceSeconds(10);
        ScheduledTask running = service.transitionTask(
                "stove-1", taskId, TaskStatus.RUNNING, null);
        assertEquals(TaskStatus.RUNNING, running.task().status());
        assertEquals(clock.instant(), running.task().startedAt());

        clock.advanceSeconds(30);
        ScheduledTask completed = service.transitionTask(
                "stove-1", taskId, TaskStatus.COMPLETED, null);
        assertEquals(TaskStatus.COMPLETED, completed.task().status());
        assertEquals(running.task().startedAt(), completed.task().startedAt());
        assertEquals(clock.instant(), completed.task().completedAt());
        assertNull(completed.queuePosition());
        assertNull(completed.scheduledStartAt());
        assertNull(completed.scheduledEndAt());

        assertThrows(InvalidTaskTransitionException.class, () -> service.transitionTask(
                "stove-1", taskId, TaskStatus.COMPLETED, null));
    }

    @Test
    void recordsFailureAndCancellation() {
        ScheduledTask failedTask = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        String failedTaskId = failedTask.task().id();
        service.transitionTask("stove-1", failedTaskId, TaskStatus.RUNNING, null);
        ScheduledTask failed = service.transitionTask(
                "stove-1", failedTaskId, TaskStatus.FAILED, "Sensor unavailable");
        assertEquals(TaskStatus.FAILED, failed.task().status());
        assertEquals("Sensor unavailable", failed.task().errorMessage());
        assertNotNull(failed.task().completedAt());

        ScheduledTask scheduled = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        String scheduledId = scheduled.task().id();
        ScheduledTask cancelled = service.cancelTask("stove-1", scheduledId);
        assertEquals(TaskStatus.CANCELLED, cancelled.task().status());
        assertNull(cancelled.task().startedAt());
        assertNotNull(cancelled.task().completedAt());

        assertThrows(InvalidTaskTransitionException.class,
                () -> service.cancelTask("stove-1", scheduledId));
        assertThrows(TaskNotFoundException.class,
                () -> service.cancelTask("stove-1", "missing"));
        assertThrows(IllegalArgumentException.class, () -> service.transitionTask(
                "stove-1", scheduledId, TaskStatus.COMPLETED, "not allowed"));
        assertEquals(2, service.listTasks("stove-1").size());
    }

    @Test
    void rejectsUnsupportedCapabilityInvalidParametersAndUnknownAppliance() {
        assertThrows(UnsupportedCapabilityException.class, () -> service.createTask(
                "plain-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> service.createTask(
                "stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 9, null, null, null)));
        assertThrows(ApplianceNotFoundException.class, () -> service.createTask(
                "missing", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null)));
        assertThrows(ApplianceNotFoundException.class, () -> service.listTasks("missing"));
    }
}
