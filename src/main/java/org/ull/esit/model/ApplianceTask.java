package org.ull.esit.model;

import java.time.Instant;

/**
 * Immutable snapshot of an automatic task assigned to an appliance.
 *
 * <p>Timestamps are {@code null} while the corresponding lifecycle stage has not been
 * reached. {@code startedAt} is set when a controller claims a scheduled task;
 * {@code completedAt} is set for terminal states. {@code errorMessage} is only set for
 * {@link TaskStatus#FAILED} tasks.</p>
 *
 * @param id            unique task identifier
 * @param applianceId   target appliance identifier
 * @param type          automatic task type
 * @param parameters    validated task parameters
 * @param status        current lifecycle status
 * @param createdAt     instant at which the task was created
 * @param startedAt     instant at which the controller started the task, or {@code null}
 * @param completedAt   instant at which the task reached a terminal state, or {@code null}
 * @param errorMessage  failure description for failed tasks, or {@code null}
 */
public record ApplianceTask(
        String id,
        String applianceId,
        TaskType type,
        TaskParameters parameters,
        TaskStatus status,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt,
        String errorMessage) {

    /**
     * Validates required fields and canonicalizes an optional error message.
     */
    public ApplianceTask {
        Validation.requireText(id, "id");
        Validation.requireText(applianceId, "applianceId");
        if (type == null) {
            throw new IllegalArgumentException("type is required");
        }
        if (parameters == null) {
            throw new IllegalArgumentException("parameters are required");
        }
        if (status == null) {
            throw new IllegalArgumentException("status is required");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("createdAt is required");
        }
        errorMessage = Validation.requireOptionalText(errorMessage, "errorMessage");
    }

    /**
     * Returns a copy of this task marked as running from the supplied instant.
     *
     * @param at the start instant
     * @return a new running task snapshot
     */
    public ApplianceTask markRunning(Instant at) {
        return new ApplianceTask(id, applianceId, type, parameters, TaskStatus.RUNNING,
                createdAt, at, null, null);
    }

    /**
     * Returns a copy of this task marked as completed at the supplied instant.
     *
     * @param at the completion instant
     * @return a new completed task snapshot
     */
    public ApplianceTask markCompleted(Instant at) {
        return new ApplianceTask(id, applianceId, type, parameters, TaskStatus.COMPLETED,
                createdAt, startedAt, at, null);
    }

    /**
     * Returns a copy of this task marked as failed at the supplied instant.
     *
     * @param at      the failure instant
     * @param message human-readable failure reason
     * @return a new failed task snapshot
     */
    public ApplianceTask markFailed(Instant at, String message) {
        return new ApplianceTask(id, applianceId, type, parameters, TaskStatus.FAILED,
                createdAt, startedAt, at, message == null || message.isBlank() ? "Task failed" : message);
    }

    /**
     * Returns a copy of this task marked as cancelled at the supplied instant.
     *
     * @param at the cancellation instant
     * @return a new cancelled task snapshot
     */
    public ApplianceTask markCancelled(Instant at) {
        return new ApplianceTask(id, applianceId, type, parameters, TaskStatus.CANCELLED,
                createdAt, startedAt, at, null);
    }
}
