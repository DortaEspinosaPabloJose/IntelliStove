package org.ull.esit.service;

import org.ull.esit.model.TaskStatus;

/**
 * Raised when a task status transition is not allowed by the task lifecycle or queue.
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

    /**
     * Creates the exception with additional detail explaining why the transition was
     * rejected.
     *
     * @param current the current task status
     * @param target  the requested target status
     * @param detail  human-readable reason for the rejection
     */
    public InvalidTaskTransitionException(TaskStatus current, TaskStatus target, String detail) {
        super("Cannot transition task from " + current + " to " + target + ": " + detail);
    }
}
