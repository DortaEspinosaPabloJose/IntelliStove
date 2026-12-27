package org.ull.esit.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.ApplianceTask;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;
import org.ull.esit.repository.InMemoryApplianceRepository;
import org.ull.esit.repository.InMemoryTaskRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies capability-checked task creation, ordering and lifecycle transitions.
 */
class TaskServiceTest {

    private MutableClock clock;
    private TaskService service;
    private Appliance stove;

    @BeforeEach
    void setUp() {
        InMemoryApplianceRepository appliances = new InMemoryApplianceRepository();
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        service = new TaskService(appliances, new InMemoryTaskRepository(), clock);
        stove = new Appliance.Builder()
                .id("stove-1")
                .name("Stove")
                .type("stove")
                .addCapability(ApplianceCapability.START_AT_LEVEL)
                .build();
        appliances.add(stove);
        appliances.add(new Appliance.Builder()
                .id("plain-1")
                .name("Plain")
                .type("other")
                .build());
    }

    @Test
    void createsPendingTaskAndListsTasksOldestFirst() {
        ApplianceTask first = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        clock.advanceSeconds(5);
        ApplianceTask second = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(10, 2, null, null, null));

        assertEquals("stove-1", first.applianceId());
        assertEquals(TaskType.START_AT_LEVEL, first.type());
        assertEquals(TaskStatus.PENDING, first.status());
        assertNull(first.startedAt());
        assertNull(first.completedAt());
        assertEquals(Instant.parse("2026-01-01T10:00:00Z"), first.createdAt());
        assertEquals(List.of(first.id(), second.id()),
                service.listTasks("stove-1").stream().map(ApplianceTask::id).toList());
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

    @Test
    void transitionsTaskThroughRunningAndCompleted() {
        ApplianceTask task = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        clock.advanceSeconds(10);
        ApplianceTask running = service.transitionTask(
                "stove-1", task.id(), TaskStatus.RUNNING, null);
        assertEquals(TaskStatus.RUNNING, running.status());
        assertEquals(clock.instant(), running.startedAt());

        clock.advanceSeconds(30);
        ApplianceTask completed = service.transitionTask(
                "stove-1", task.id(), TaskStatus.COMPLETED, null);
        assertEquals(TaskStatus.COMPLETED, completed.status());
        assertEquals(running.startedAt(), completed.startedAt());
        assertEquals(clock.instant(), completed.completedAt());

        assertThrows(InvalidTaskTransitionException.class, () -> service.transitionTask(
                "stove-1", task.id(), TaskStatus.COMPLETED, null));
    }

    @Test
    void recordsFailureAndCancellation() {
        ApplianceTask failedTask = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        service.transitionTask("stove-1", failedTask.id(), TaskStatus.RUNNING, null);
        ApplianceTask failed = service.transitionTask(
                "stove-1", failedTask.id(), TaskStatus.FAILED, "Sensor unavailable");
        assertEquals(TaskStatus.FAILED, failed.status());
        assertEquals("Sensor unavailable", failed.errorMessage());
        assertNotNull(failed.completedAt());

        ApplianceTask pending = service.createTask("stove-1", TaskType.START_AT_LEVEL,
                new TaskParameters(30, 4, null, null, null));
        ApplianceTask cancelled = service.cancelTask("stove-1", pending.id());
        assertEquals(TaskStatus.CANCELLED, cancelled.status());
        assertNull(cancelled.startedAt());
        assertNotNull(cancelled.completedAt());

        assertThrows(InvalidTaskTransitionException.class,
                () -> service.cancelTask("stove-1", pending.id()));
        assertThrows(TaskNotFoundException.class,
                () -> service.cancelTask("stove-1", "missing"));
        assertThrows(IllegalArgumentException.class, () -> service.transitionTask(
                "stove-1", pending.id(), TaskStatus.COMPLETED, "not allowed"));
        assertTrue(service.listTasks("stove-1").size() == 2);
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
