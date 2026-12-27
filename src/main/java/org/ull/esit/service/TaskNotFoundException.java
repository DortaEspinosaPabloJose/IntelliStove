package org.ull.esit.service;

/**
 * Raised when a task operation references an unknown task for an appliance.
 */
public final class TaskNotFoundException extends RuntimeException {

    /**
     * Creates the exception for the missing task.
     *
     * @param applianceId the appliance identifier used in the lookup
     * @param taskId      the task identifier that was not found
     */
    public TaskNotFoundException(String applianceId, String taskId) {
        super("Task not found: " + taskId + " for appliance " + applianceId);
    }
}
