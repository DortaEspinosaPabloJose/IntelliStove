package org.ull.esit.model;

import java.time.Instant;
import java.util.Objects;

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

    public String applianceId() {
        return applianceId;
    }

    public Instant timestamp() {
        return timestamp;
    }

    public Double temperature() {
        return temperature;
    }

    public Double powerUsage() {
        return powerUsage;
    }

    public OperatingState operatingState() {
        return operatingState;
    }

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

    @Override
    public int hashCode() {
        return Objects.hash(applianceId, timestamp, temperature, powerUsage, operatingState);
    }

    public static final class Builder {

        private String applianceId;
        private Instant timestamp;
        private Double temperature;
        private Double powerUsage;
        private OperatingState operatingState;

        public Builder applianceId(String applianceId) {
            this.applianceId = applianceId;
            return this;
        }

        public Builder timestamp(Instant timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Builder temperature(Double temperature) {
            this.temperature = temperature;
            return this;
        }

        public Builder powerUsage(Double powerUsage) {
            this.powerUsage = powerUsage;
            return this;
        }

        public Builder operatingState(OperatingState operatingState) {
            this.operatingState = operatingState;
            return this;
        }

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
