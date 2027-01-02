package org.ull.esit.appliances;

import org.ull.esit.model.TaskStatus;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * Executes server-assigned tasks for one simulated appliance and produces its telemetry.
 *
 * <p>On every tick the controller polls the central server for tasks. It claims the
 * queue-head scheduled task when idle, reports task completion when the simulated effect
 * finishes, and clears task effects if the task was cancelled or removed. One active
 * task is executed at a time; remaining scheduled tasks wait for the appliance to become
 * idle.</p>
 */
final class SimulatedApplianceController {

    private final SimulatedAppliance appliance;
    private final SimulatorClient client;
    private String activeTaskId;

    /**
     * Creates a controller for one simulated appliance.
     *
     * @param appliance the simulated appliance definition
     * @param client    HTTP client used to poll and update tasks
     * @throws IllegalArgumentException if an argument is {@code null}
     */
    SimulatedApplianceController(SimulatedAppliance appliance, SimulatorClient client) {
        if (appliance == null) {
            throw new IllegalArgumentException("appliance is required");
        }
        if (client == null) {
            throw new IllegalArgumentException("client is required");
        }
        this.appliance = appliance;
        this.client = client;
    }

    /**
     * Returns the simulated appliance managed by this controller.
     *
     * @return the appliance definition
     */
    SimulatedAppliance appliance() {
        return appliance;
    }

    /**
     * Polls tasks, updates simulated task state and generates the next telemetry reading.
     *
     * @param timestamp current simulation instant
     * @return the telemetry reading to publish
     * @throws IOException          if polling tasks or reporting status fails
     * @throws InterruptedException if an HTTP request is interrupted
     */
    SimulatedReading tick(Instant timestamp) throws IOException, InterruptedException {
        List<SimulatedTask> tasks = client.fetchTasks(appliance.id());
        reconcileTask(tasks, timestamp);
        SimulatedReading reading = appliance.nextReading(timestamp);
        if (activeTaskId != null && appliance.isTaskComplete(timestamp)) {
            client.updateTaskStatus(appliance.id(), activeTaskId, TaskStatus.COMPLETED, null);
            activeTaskId = null;
            appliance.clearTask();
        }
        return reading;
    }

    private void reconcileTask(List<SimulatedTask> tasks, Instant timestamp)
            throws IOException, InterruptedException {
        if (activeTaskId != null) {
            SimulatedTask active = tasks.stream()
                    .filter(task -> task.id().equals(activeTaskId))
                    .findFirst()
                    .orElse(null);
            if (active == null || active.status() != TaskStatus.RUNNING) {
                activeTaskId = null;
                appliance.clearTask();
            }
        }
        if (activeTaskId != null) {
            return;
        }
        for (SimulatedTask task : tasks) {
            if (task.status() == TaskStatus.SCHEDULED) {
                client.updateTaskStatus(appliance.id(), task.id(), TaskStatus.RUNNING, null);
                appliance.beginTask(task.type(), task.parameters(), timestamp);
                activeTaskId = task.id();
                return;
            }
            if (task.status() == TaskStatus.RUNNING) {
                Instant startedAt = task.startedAt() == null ? timestamp : task.startedAt();
                if (startedAt.isAfter(timestamp)) {
                    startedAt = timestamp;
                }
                appliance.beginTask(task.type(), task.parameters(), startedAt);
                activeTaskId = task.id();
                return;
            }
        }
    }
}
