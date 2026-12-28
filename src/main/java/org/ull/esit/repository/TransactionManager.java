package org.ull.esit.repository;

import java.util.function.Supplier;

/**
 * Minimal transaction boundary used by services that coordinate multiple repositories.
 *
 * <p>Repositories share the same persistence connection and run their own single-call
 * transactions. A service can group several repository calls into one atomic unit by
 * invoking them inside {@link #run(Runnable)} or {@link #call(Supplier)}. Implementations
 * must support nested calls so repository methods invoked from inside an outer service
 * transaction join that transaction instead of starting a new one.</p>
 */
public interface TransactionManager {

    /**
     * Runs an operation inside a transaction, rolling back if it throws.
     *
     * @param work the operation to execute; must not be {@code null}
     * @throws IllegalArgumentException if {@code work} is {@code null}
     */
    void run(Runnable work);

    /**
     * Runs an operation inside a transaction and returns its result.
     *
     * @param work the operation to execute; must not be {@code null}
     * @param <T>  result type
     * @return the value returned by {@code work}
     * @throws IllegalArgumentException if {@code work} is {@code null}
     */
    <T> T call(Supplier<T> work);
}
