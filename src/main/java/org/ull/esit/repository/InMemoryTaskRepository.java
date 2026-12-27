package org.ull.esit.repository;

import org.ull.esit.model.ApplianceTask;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe, in-memory store for automatic appliance tasks.
 *
 * <p>Tasks are held only for the lifetime of the server instance and are not persisted.</p>
 */
public final class InMemoryTaskRepository {

    private final Map<String, ApplianceTask> tasks = new ConcurrentHashMap<>();

    /**
     * Stores a task snapshot, replacing any previous snapshot with the same identifier.
     *
     * @param task the task to store; must not be {@code null}
     * @throws IllegalArgumentException if {@code task} is {@code null}
     */
    public void save(ApplianceTask task) {
        if (task == null) {
            throw new IllegalArgumentException("task is required");
        }
        tasks.put(task.id(), task);
    }

    /**
     * Finds a task by its identifier.
     *
     * @param taskId the task identifier
     * @return the matching task, or an empty optional when it does not exist
     */
    public Optional<ApplianceTask> findById(String taskId) {
        return Optional.ofNullable(taskId == null ? null : tasks.get(taskId));
    }

    /**
     * Returns all tasks for one appliance ordered by creation time, oldest first.
     *
     * @param applianceId the appliance identifier
     * @return an immutable list of task snapshots
     */
    public List<ApplianceTask> findByAppliance(String applianceId) {
        return tasks.values().stream()
                .filter(task -> task.applianceId().equals(applianceId))
                .sorted(Comparator.comparing(ApplianceTask::createdAt).thenComparing(ApplianceTask::id))
                .toList();
    }
}
