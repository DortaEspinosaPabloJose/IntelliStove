package org.ull.esit.service;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceTask;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;
import org.ull.esit.repository.InMemoryApplianceRepository;
import org.ull.esit.repository.InMemoryTaskRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Application service coordinating capability-checked task creation and lifecycle updates.
 *
 * <p>Task mutations are synchronized so state transitions remain consistent across
 * concurrent HTTP requests. Times are taken from the injected clock to keep tests
 * deterministic.</p>
 */
public final class TaskService {

    private final InMemoryApplianceRepository applianceRepository;
    private final InMemoryTaskRepository taskRepository;
    private final Clock clock;

    /**
     * Creates a task service backed by the supplied repositories and clock.
     *
     * @param applianceRepository repository used to validate appliance identifiers and
     *                            capabilities; must not be {@code null}
     * @param taskRepository      task store; must not be {@code null}
     * @param clock               clock used to timestamp task transitions; must not be
     *                            {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public TaskService(
            InMemoryApplianceRepository applianceRepository,
            InMemoryTaskRepository taskRepository,
            Clock clock) {
        if (applianceRepository == null) {
            throw new IllegalArgumentException("applianceRepository is required");
        }
        if (taskRepository == null) {
            throw new IllegalArgumentException("taskRepository is required");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock is required");
        }
        this.applianceRepository = applianceRepository;
        this.taskRepository = taskRepository;
        this.clock = clock;
    }

    /**
     * Creates a pending task after validating capability support and task parameters.
     *
     * @param applianceId the target appliance identifier
     * @param type        the automatic task type
     * @param parameters  the task parameters
     * @return the created pending task
     * @throws ApplianceNotFoundException     if the appliance is not registered
     * @throws UnsupportedCapabilityException if the appliance does not advertise the task
     *                                        capability
     * @throws IllegalArgumentException       if the type or parameters are invalid
     */
    public synchronized ApplianceTask createTask(
            String applianceId, TaskType type, TaskParameters parameters) {
        Appliance appliance = requireAppliance(applianceId);
        if (type == null) {
            throw new IllegalArgumentException("type is required");
        }
        if (!appliance.hasCapability(type.capability())) {
            throw new UnsupportedCapabilityException(applianceId, type.capability());
        }
        type.validate(parameters);
        ApplianceTask task = new ApplianceTask(
                UUID.randomUUID().toString(),
                applianceId,
                type,
                parameters,
                TaskStatus.PENDING,
                clock.instant(),
                null,
                null,
                null);
        taskRepository.save(task);
        return task;
    }

    /**
     * Lists all tasks for a registered appliance ordered by creation time, oldest first.
     *
     * @param applianceId the appliance identifier
     * @return an immutable list of task snapshots
     * @throws ApplianceNotFoundException if the appliance is not registered
     */
    public List<ApplianceTask> listTasks(String applianceId) {
        requireAppliance(applianceId);
        return taskRepository.findByAppliance(applianceId);
    }

    /**
     * Applies a valid controller-driven status transition to a task.
     *
     * <p>Allowed transitions are {@code PENDING -> RUNNING}, {@code RUNNING -> COMPLETED}
     * and {@code RUNNING -> FAILED}. Failing a task stores an optional error message.</p>
     *
     * @param applianceId  the appliance identifier owning the task
     * @param taskId       the task identifier
     * @param target       the requested target status
     * @param errorMessage optional failure description for {@code FAILED} transitions
     * @return the updated task snapshot
     * @throws ApplianceNotFoundException    if the appliance is not registered
     * @throws TaskNotFoundException         if the task does not exist for the appliance
     * @throws InvalidTaskTransitionException if the transition is not allowed
     * @throws IllegalArgumentException      if the target or error message is invalid
     */
    public synchronized ApplianceTask transitionTask(
            String applianceId, String taskId, TaskStatus target, String errorMessage) {
        requireAppliance(applianceId);
        if (target == null) {
            throw new IllegalArgumentException("status is required");
        }
        if (target == TaskStatus.CANCELLED) {
            throw new IllegalArgumentException("Use the cancel endpoint to cancel a task");
        }
        if (target == TaskStatus.PENDING) {
            throw new InvalidTaskTransitionException(TaskStatus.PENDING, target);
        }
        if (errorMessage != null && target != TaskStatus.FAILED) {
            throw new IllegalArgumentException("errorMessage is only allowed for FAILED tasks");
        }
        ApplianceTask task = requireTask(applianceId, taskId);
        Instant now = clock.instant();
        ApplianceTask updated;
        if (task.status() == TaskStatus.PENDING && target == TaskStatus.RUNNING) {
            updated = task.markRunning(now);
        } else if (task.status() == TaskStatus.RUNNING && target == TaskStatus.COMPLETED) {
            updated = task.markCompleted(now);
        } else if (task.status() == TaskStatus.RUNNING && target == TaskStatus.FAILED) {
            updated = task.markFailed(now, errorMessage);
        } else {
            throw new InvalidTaskTransitionException(task.status(), target);
        }
        taskRepository.save(updated);
        return updated;
    }

    /**
     * Cancels a pending or running task.
     *
     * @param applianceId the appliance identifier owning the task
     * @param taskId      the task identifier
     * @return the cancelled task snapshot
     * @throws ApplianceNotFoundException     if the appliance is not registered
     * @throws TaskNotFoundException          if the task does not exist for the appliance
     * @throws InvalidTaskTransitionException if the task is already in a terminal state
     */
    public synchronized ApplianceTask cancelTask(String applianceId, String taskId) {
        requireAppliance(applianceId);
        ApplianceTask task = requireTask(applianceId, taskId);
        if (!task.status().isActive()) {
            throw new InvalidTaskTransitionException(task.status(), TaskStatus.CANCELLED);
        }
        ApplianceTask updated = task.markCancelled(clock.instant());
        taskRepository.save(updated);
        return updated;
    }

    private Appliance requireAppliance(String applianceId) {
        return applianceRepository.findById(applianceId)
                .orElseThrow(() -> new ApplianceNotFoundException(applianceId));
    }

    private ApplianceTask requireTask(String applianceId, String taskId) {
        return taskRepository.findById(taskId)
                .filter(task -> task.applianceId().equals(applianceId))
                .orElseThrow(() -> new TaskNotFoundException(applianceId, taskId));
    }
}
