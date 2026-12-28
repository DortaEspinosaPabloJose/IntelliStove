package org.ull.esit.repository;

import org.ull.esit.model.ApplianceTask;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for automatic tasks with stable per-appliance FIFO ordering.
 */
public interface TaskRepository {

    /**
     * Inserts a new task or updates an existing task snapshot without changing its queue
     * sequence.
     *
     * @param task the task snapshot to store; must not be {@code null}
     * @throws IllegalArgumentException if {@code task} is {@code null}
     */
    void save(ApplianceTask task);

    /**
     * Finds a task by its identifier.
     *
     * @param taskId the task identifier
     * @return the matching task, or an empty optional when it does not exist
     */
    Optional<ApplianceTask> findById(String taskId);

    /**
     * Returns all tasks for one appliance in creation/queue order, oldest first.
     *
     * @param applianceId the appliance identifier
     * @return an immutable list of tasks ordered by persisted queue sequence
     */
    List<ApplianceTask> findByAppliance(String applianceId);

    /**
     * Deletes terminal tasks whose completion instant precedes the cutoff.
     *
     * @param cutoff exclusive upper bound for completion instants
     * @return number of tasks deleted
     */
    int deleteFinishedBefore(Instant cutoff);

    /**
     * Deletes all terminal tasks regardless of completion time.
     *
     * @return number of tasks deleted
     */
    int deleteFinished();

    /**
     * Deletes every task.
     *
     * @return number of tasks deleted
     */
    int deleteAll();

    /**
     * Returns whether any task is currently scheduled or running.
     *
     * @return {@code true} when at least one unfinished task exists
     */
    boolean hasActiveTasks();
}
