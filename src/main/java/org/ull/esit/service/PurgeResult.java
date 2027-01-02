package org.ull.esit.service;

/**
 * Outcome of one expired-data retention pass.
 *
 * @param telemetryReadings number of expired telemetry history readings removed
 * @param latestReadings    number of expired latest readings removed
 * @param finishedTasks     number of expired terminal tasks removed
 */
public record PurgeResult(int telemetryReadings, int latestReadings, int finishedTasks) {
}
