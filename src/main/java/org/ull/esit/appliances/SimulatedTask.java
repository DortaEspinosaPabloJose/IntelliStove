package org.ull.esit.appliances;

import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskStatus;
import org.ull.esit.model.TaskType;

import java.time.Instant;

/**
 * Task data fetched from the central server by the simulator controller.
 *
 * @param id         task identifier
 * @param type       automatic task type
 * @param parameters validated task parameters
 * @param status     current task status
 * @param startedAt  server-recorded start instant, or {@code null}
 */
record SimulatedTask(
        String id,
        TaskType type,
        TaskParameters parameters,
        TaskStatus status,
        Instant startedAt) {
}
