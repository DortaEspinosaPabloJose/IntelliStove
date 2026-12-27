package org.ull.esit.service;

import org.ull.esit.model.TaskStatus;

/**
 * Raised when a task status transition is not allowed by the task lifecycle.
 */
public final class InvalidTaskTransitionException extends RuntimeException {

    /**
     * Creates the exception for the rejected status transition.
     *
     * @param current the current task status
     * @param target  the requested target status
     */
    public InvalidTaskTransitionException(TaskStatus current, TaskStatus target) {
        super("Cannot transition task from " + current + " to " + target);
    }
}
