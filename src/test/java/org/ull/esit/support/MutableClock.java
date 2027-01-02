package org.ull.esit.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Deterministic test clock whose instant can be advanced by tests.
 */
public final class MutableClock extends Clock {

    private Instant instant;

    /**
     * Creates a UTC clock fixed at the supplied instant.
     *
     * @param instant initial instant
     */
    public MutableClock(Instant instant) {
        if (instant == null) {
            throw new IllegalArgumentException("instant is required");
        }
        this.instant = instant;
    }

    /**
     * Advances the clock by the supplied number of seconds.
     *
     * @param seconds number of seconds to add; may be negative
     */
    public void advanceSeconds(long seconds) {
        instant = instant.plusSeconds(seconds);
    }

    /**
     * Advances the clock by the supplied duration.
     *
     * @param duration duration to add
     */
    public void advance(Duration duration) {
        instant = instant.plus(duration);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return instant;
    }
}
