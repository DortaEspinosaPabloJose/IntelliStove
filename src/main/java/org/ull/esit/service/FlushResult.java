package org.ull.esit.service;

/**
 * Outcome of a user-triggered data flush.
 *
 * @param fullReset               whether appliance registrations were included
 * @param appliancesRemoved       number of registered appliances removed
 * @param latestReadingsRemoved   number of latest telemetry readings removed
 * @param telemetryReadingsRemoved number of telemetry history readings removed
 * @param trackingSessionsRemoved number of completed tracking sessions removed
 * @param tasksRemoved            number of finished tasks removed
 */
public record FlushResult(
        boolean fullReset,
        int appliancesRemoved,
        int latestReadingsRemoved,
        int telemetryReadingsRemoved,
        int trackingSessionsRemoved,
        int tasksRemoved) {
}
