package org.ull.esit.model;

import java.util.List;

/**
 * Current tracking state for one appliance.
 *
 * @param active    the active tracking summary, or {@code null} when tracking is stopped
 * @param completed completed session summaries, newest first
 */
public record UsageTrackingState(UsageSessionSummary active, List<UsageSessionSummary> completed) {

    /**
     * Copies the completed list to keep the snapshot immutable.
     */
    public UsageTrackingState {
        completed = List.copyOf(completed);
    }
}
