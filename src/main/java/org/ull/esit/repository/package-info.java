/**
 * Persistence contracts and SQLite-backed storage components for appliances, telemetry,
 * usage-tracking sessions and automatic tasks.
 *
 * <p>The repository interfaces isolate services from JDBC details, while
 * {@link org.ull.esit.repository.SqliteDatabase} provides the shared connection,
 * schema initialization and transaction coordination used by the SQLite
 * implementations.</p>
 */
package org.ull.esit.repository;
