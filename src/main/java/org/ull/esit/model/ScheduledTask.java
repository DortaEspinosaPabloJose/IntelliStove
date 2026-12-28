package org.ull.esit.model;

import java.time.Instant;

/**
 * Task snapshot enriched with derived queue position and estimated schedule information.
 *
 * <p>Queue metadata is computed by the task service from the appliance's ordered active
 * tasks and the current clock. Terminal tasks have a {@code null} queue position and
 * {@code null} scheduled instants. Tasks waiting behind a task with unknown duration, such
 * as {@link TaskType#PREHEAT}, also omit their estimated schedule.</p>
 *
 * @param task             persisted task snapshot
 * @param queuePosition    1-based position among active tasks, or {@code null} for terminal
 *                         tasks
 * @param scheduledStartAt estimated or actual start instant, or {@code null} when unknown
 * @param scheduledEndAt   estimated completion instant, or {@code null} when unknown
 */
public record ScheduledTask(
        ApplianceTask task,
        Integer queuePosition,
        Instant scheduledStartAt,
        Instant scheduledEndAt) {

    /**
     * Validates the wrapped task.
     */
    public ScheduledTask {
        if (task == null) {
            throw new IllegalArgumentException("task is required");
        }
    }
}
