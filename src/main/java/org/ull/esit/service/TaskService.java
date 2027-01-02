package org.ull.esit.service;

import org.ull.esit.model.Appliance;
import org.ull.esit.model.ApplianceTask;
import org.ull.esit.model.ScheduledTask;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;
import org.ull.esit.repository.ApplianceRepository;
import org.ull.esit.repository.TaskRepository;
import org.ull.esit.repository.TransactionManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application service coordinating capability-checked task creation, FIFO scheduling and
 * lifecycle updates.
 *
 * <p>Tasks for an appliance are persisted in creation order and exposed as
 * {@link ScheduledTask} views with a queue position and estimated start/end instants.
 * Only the queue head may start and an appliance may have at most one running task.
 * Capability support is the only compatibility restriction: any number of supported tasks
 * can be queued for sequential execution. Task mutations are synchronized and transactional
 * so state transitions remain consistent across concurrent HTTP requests.</p>
 */
public final class TaskService {

    private final ApplianceRepository applianceRepository;
    private final TaskRepository taskRepository;
    private final TransactionManager transactions;
    private final RetentionService retentionService;
    private final Clock clock;

    /**
     * Creates a task service backed by the supplied repositories, transaction coordinator,
     * retention service and clock.
     *
     * @param applianceRepository repository used to validate appliance identifiers and
     *                            capabilities; must not be {@code null}
     * @param taskRepository      task store; must not be {@code null}
     * @param transactions        transaction coordinator shared with the repositories; must
     *                            not be {@code null}
     * @param retentionService    service applied to purge expired finished tasks; must not
     *                            be {@code null}
     * @param clock               clock used to timestamp task transitions and estimates; must
     *                            not be {@code null}
     * @throws IllegalArgumentException if any dependency is {@code null}
     */
    public TaskService(
            ApplianceRepository applianceRepository,
            TaskRepository taskRepository,
            TransactionManager transactions,
            RetentionService retentionService,
            Clock clock) {
        if (applianceRepository == null) {
            throw new IllegalArgumentException("applianceRepository is required");
        }
        if (taskRepository == null) {
            throw new IllegalArgumentException("taskRepository is required");
        }
        if (transactions == null) {
            throw new IllegalArgumentException("transactions is required");
        }
        if (retentionService == null) {
            throw new IllegalArgumentException("retentionService is required");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock is required");
        }
        this.applianceRepository = applianceRepository;
        this.taskRepository = taskRepository;
        this.transactions = transactions;
        this.retentionService = retentionService;
        this.clock = clock;
    }

    /**
     * Creates a scheduled task after validating capability support and task parameters.
     *
     * <p>The task is appended to the appliance's FIFO queue. Only capability support and
     * parameter validity reject creation; supported tasks never conflict with queued
     * tasks.</p>
     *
     * @param applianceId the target appliance identifier
     * @param type        the automatic task type
     * @param parameters  the task parameters
     * @return the created task with its derived queue position and schedule
     * @throws ApplianceNotFoundException     if the appliance is not registered
     * @throws UnsupportedCapabilityException if the appliance does not advertise the task
     *                                        capability
     * @throws IllegalArgumentException       if the type or parameters are invalid
     */
    public synchronized ScheduledTask createTask(
            String applianceId, TaskType type, TaskParameters parameters) {
        retentionService.purgeExpired();
        return transactions.call(() -> {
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
                    TaskStatus.SCHEDULED,
                    clock.instant(),
                    null,
                    null,
                    null);
            taskRepository.save(task);
            return requireView(applianceId, task.id());
        });
    }

    /**
     * Lists all tasks for a registered appliance ordered by queue creation sequence, oldest
     * first, enriched with queue position and schedule estimates.
     *
     * @param applianceId the appliance identifier
     * @return an immutable list of scheduled task views
     * @throws ApplianceNotFoundException if the appliance is not registered
     */
    public synchronized List<ScheduledTask> listTasks(String applianceId) {
        retentionService.purgeExpired();
        requireAppliance(applianceId);
        return buildViews(taskRepository.findByAppliance(applianceId), clock.instant());
    }

    /**
     * Applies a valid controller-driven status transition to a task.
     *
     * <p>Allowed transitions are {@code SCHEDULED -> RUNNING} for the queue head when no
     * task is already running, {@code RUNNING -> COMPLETED} and {@code RUNNING -> FAILED}.
     * Failing a task stores an optional error message.</p>
     *
     * @param applianceId  the appliance identifier owning the task
     * @param taskId       the task identifier
     * @param target       the requested target status
     * @param errorMessage optional failure description for {@code FAILED} transitions
     * @return the updated task view with recalculated queue metadata
     * @throws ApplianceNotFoundException     if the appliance is not registered
     * @throws TaskNotFoundException          if the task does not exist for the appliance
     * @throws InvalidTaskTransitionException if the transition is not allowed or the task is
     *                                        not next in the queue
     * @throws IllegalArgumentException       if the target or error message is invalid
     */
    public synchronized ScheduledTask transitionTask(
            String applianceId, String taskId, TaskStatus target, String errorMessage) {
        retentionService.purgeExpired();
        return transactions.call(() -> {
            requireAppliance(applianceId);
            if (target == null) {
                throw new IllegalArgumentException("status is required");
            }
            if (target == TaskStatus.CANCELLED) {
                throw new IllegalArgumentException("Use the cancel endpoint to cancel a task");
            }
            if (target == TaskStatus.SCHEDULED) {
                throw new IllegalArgumentException("Tasks cannot be transitioned back to SCHEDULED");
            }
            if (errorMessage != null && target != TaskStatus.FAILED) {
                throw new IllegalArgumentException("errorMessage is only allowed for FAILED tasks");
            }
            ApplianceTask task = requireTask(applianceId, taskId);
            Instant now = clock.instant();
            ApplianceTask updated;
            if (task.status() == TaskStatus.SCHEDULED && target == TaskStatus.RUNNING) {
                requireQueueHead(applianceId, task);
                updated = task.markRunning(now);
            } else if (task.status() == TaskStatus.RUNNING && target == TaskStatus.COMPLETED) {
                updated = task.markCompleted(now);
            } else if (task.status() == TaskStatus.RUNNING && target == TaskStatus.FAILED) {
                updated = task.markFailed(now, errorMessage);
            } else {
                throw new InvalidTaskTransitionException(task.status(), target);
            }
            taskRepository.save(updated);
            return requireView(applianceId, updated.id());
        });
    }

    /**
     * Cancels a scheduled or running task.
     *
     * <p>Cancelling the queue head promotes the next scheduled task; cancelling a queued
     * task simply removes it from the queue.</p>
     *
     * @param applianceId the appliance identifier owning the task
     * @param taskId      the task identifier
     * @return the cancelled task view
     * @throws ApplianceNotFoundException     if the appliance is not registered
     * @throws TaskNotFoundException          if the task does not exist for the appliance
     * @throws InvalidTaskTransitionException if the task is already in a terminal state
     */
    public synchronized ScheduledTask cancelTask(String applianceId, String taskId) {
        retentionService.purgeExpired();
        return transactions.call(() -> {
            requireAppliance(applianceId);
            ApplianceTask task = requireTask(applianceId, taskId);
            if (!task.status().isActive()) {
                throw new InvalidTaskTransitionException(task.status(), TaskStatus.CANCELLED);
            }
            ApplianceTask updated = task.markCancelled(clock.instant());
            taskRepository.save(updated);
            return requireView(applianceId, updated.id());
        });
    }

    private void requireQueueHead(String applianceId, ApplianceTask task) {
        List<ApplianceTask> activeTasks = taskRepository.findByAppliance(applianceId).stream()
                .filter(candidate -> candidate.status().isActive())
                .toList();
        boolean hasRunningTask = activeTasks.stream()
                .anyMatch(candidate -> candidate.status() == TaskStatus.RUNNING);
        if (hasRunningTask) {
            throw new InvalidTaskTransitionException(task.status(), TaskStatus.RUNNING,
                    "another task is already running");
        }
        if (activeTasks.isEmpty() || !activeTasks.getFirst().id().equals(task.id())) {
            throw new InvalidTaskTransitionException(task.status(), TaskStatus.RUNNING,
                    "task is not at the head of the queue");
        }
    }

    private ScheduledTask requireView(String applianceId, String taskId) {
        return buildViews(taskRepository.findByAppliance(applianceId), clock.instant()).stream()
                .filter(view -> view.task().id().equals(taskId))
                .findFirst()
                .orElseThrow(() -> new TaskNotFoundException(applianceId, taskId));
    }

    /**
     * Computes derived queue positions and schedule estimates for all tasks of one
     * appliance. Active tasks occupy consecutive queue positions; terminal tasks expose no
     * queue metadata.
     */
    private static List<ScheduledTask> buildViews(List<ApplianceTask> tasks, Instant now) {
        Map<String, ScheduledTask> activeViews = new HashMap<>();
        Instant nextStart = now;
        boolean startKnown = true;
        int position = 0;

        for (ApplianceTask task : tasks) {
            if (!task.status().isActive()) {
                continue;
            }
            position++;
            Instant scheduledStart = null;
            Instant scheduledEnd = null;
            if (task.status() == TaskStatus.RUNNING) {
                scheduledStart = task.startedAt() == null ? now : task.startedAt();
                Duration duration = estimatedDuration(task);
                if (duration != null) {
                    scheduledEnd = scheduledStart.plus(duration);
                    nextStart = scheduledEnd.isAfter(now) ? scheduledEnd : now;
                    startKnown = true;
                } else {
                    startKnown = false;
                }
            } else if (startKnown) {
                scheduledStart = nextStart;
                Duration duration = estimatedDuration(task);
                if (duration != null) {
                    scheduledEnd = scheduledStart.plus(duration);
                    nextStart = scheduledEnd.isAfter(now) ? scheduledEnd : now;
                } else {
                    startKnown = false;
                }
            }
            activeViews.put(task.id(),
                    new ScheduledTask(task, position, scheduledStart, scheduledEnd));
        }

        List<ScheduledTask> views = new ArrayList<>();
        for (ApplianceTask task : tasks) {
            ScheduledTask activeView = activeViews.get(task.id());
            views.add(activeView != null
                    ? activeView
                    : new ScheduledTask(task, null, null, null));
        }
        return List.copyOf(views);
    }

    /**
     * Returns the estimated duration of a task, or {@code null} for PREHEAT because its
     * duration depends on the appliance reaching the target temperature.
     */
    private static Duration estimatedDuration(ApplianceTask task) {
        if (task.type() == TaskType.PREHEAT) {
            return null;
        }
        TaskParameters parameters = task.parameters();
        long minutes = parameters.durationMinutes() == null ? 0 : parameters.durationMinutes();
        if (task.type() == TaskType.DELAYED_START && parameters.delayMinutes() != null) {
            minutes += parameters.delayMinutes();
        }
        return Duration.ofMinutes(minutes);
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
