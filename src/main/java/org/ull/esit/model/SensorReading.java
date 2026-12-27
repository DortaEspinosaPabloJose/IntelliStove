package org.ull.esit.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Immutable telemetry sample reported for one appliance.
 *
 * <p>The appliance identifier and timestamp are required, and at least one of
 * temperature, power usage or operating state must be present. Temperature and power
 * usage, when supplied, must be finite numbers. Equality and hash code are value-based
 * across all fields.</p>
 */
public final class SensorReading {

    private final String applianceId;
    private final Instant timestamp;
    private final Double temperature;
    private final Double powerUsage;
    private final OperatingState operatingState;

    private SensorReading(Builder builder) {
        this.applianceId = builder.applianceId;
        this.timestamp = builder.timestamp;
        this.temperature = builder.temperature;
        this.powerUsage = builder.powerUsage;
        this.operatingState = builder.operatingState;
    }

    /**
     * Returns the identifier of the appliance that produced this reading.
     *
     * @return the appliance identifier
     */
    public String applianceId() {
        return applianceId;
    }

    /**
     * Returns the instant at which the reading was captured.
     *
     * @return the reading timestamp
     */
    public Instant timestamp() {
        return timestamp;
    }

    /**
     * Returns the optional temperature measurement.
     *
     * @return the temperature, or {@code null} when it was not reported
     */
    public Double temperature() {
        return temperature;
    }

    /**
     * Returns the optional power usage measurement.
     *
     * @return the power usage, or {@code null} when it was not reported
     */
    public Double powerUsage() {
        return powerUsage;
    }

    /**
     * Returns the optional reported operating state.
     *
     * @return the operating state, or {@code null} when it was not reported
     */
    public OperatingState operatingState() {
        return operatingState;
    }

    /**
     * Compares this reading with another object by value.
     *
     * @param other the object to compare with
     * @return {@code true} if {@code other} is a {@code SensorReading} with equal fields
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SensorReading reading)) {
            return false;
        }
        return applianceId.equals(reading.applianceId)
                && timestamp.equals(reading.timestamp)
                && Objects.equals(temperature, reading.temperature)
                && Objects.equals(powerUsage, reading.powerUsage)
                && operatingState == reading.operatingState;
    }

    /**
     * Returns a hash code consistent with {@link #equals(Object)}.
     *
     * @return the hash code of all reading fields
     */
    @Override
    public int hashCode() {
        return Objects.hash(applianceId, timestamp, temperature, powerUsage, operatingState);
    }

    /**
     * Mutable builder for {@link SensorReading}. Required fields and measurement presence
     * are validated by {@link #build()}, which produces an immutable instance.
     */
    public static final class Builder {

        private String applianceId;
        private Instant timestamp;
        private Double temperature;
        private Double powerUsage;
        private OperatingState operatingState;

        /**
         * Sets the required source appliance identifier.
         *
         * @param applianceId the appliance identifier
         * @return this builder
         */
        public Builder applianceId(String applianceId) {
            this.applianceId = applianceId;
            return this;
        }

        /**
         * Sets the required reading timestamp.
         *
         * @param timestamp the reading timestamp
         * @return this builder
         */
        public Builder timestamp(Instant timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        /**
         * Sets the optional temperature measurement.
         *
         * @param temperature the finite temperature value, or {@code null} to omit it
         * @return this builder
         */
        public Builder temperature(Double temperature) {
            this.temperature = temperature;
            return this;
        }

        /**
         * Sets the optional power usage measurement.
         *
         * @param powerUsage the finite power usage value, or {@code null} to omit it
         * @return this builder
         */
        public Builder powerUsage(Double powerUsage) {
            this.powerUsage = powerUsage;
            return this;
        }

        /**
         * Sets the optional operating state.
         *
         * @param operatingState the operating state, or {@code null} to omit it
         * @return this builder
         */
        public Builder operatingState(OperatingState operatingState) {
            this.operatingState = operatingState;
            return this;
        }

        /**
         * Validates the accumulated fields and builds an immutable reading.
         *
         * @return a new {@link SensorReading}
         * @throws IllegalArgumentException if the appliance identifier is missing or blank,
         *                                  the timestamp is {@code null}, a supplied
         *                                  measurement is non-finite, or no measurement or
         *                                  operating state is present
         */
        public SensorReading build() {
            this.applianceId = Validation.requireText(applianceId, "applianceId");
            if (timestamp == null) {
                throw new IllegalArgumentException("timestamp is required");
            }
            if (temperature != null) {
                this.temperature = Validation.requireFinite(temperature, "temperature");
            }
            if (powerUsage != null) {
                this.powerUsage = Validation.requireFinite(powerUsage, "powerUsage");
            }
            if (temperature == null && powerUsage == null && operatingState == null) {
                throw new IllegalArgumentException(
                        "at least one of temperature, powerUsage or operatingState is required");
            }
            return new SensorReading(this);
        }
    }
}
