package org.ull.esit.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class ConfigurationRequest {

    private final String applianceId;
    private final Map<String, Object> parameters;

    private ConfigurationRequest(Builder builder) {
        this.applianceId = builder.applianceId;
        this.parameters = Collections.unmodifiableMap(new LinkedHashMap<>(builder.parameters));
    }

    public String applianceId() {
        return applianceId;
    }

    public Map<String, Object> parameters() {
        return parameters;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ConfigurationRequest request)) {
            return false;
        }
        return applianceId.equals(request.applianceId) && parameters.equals(request.parameters);
    }

    @Override
    public int hashCode() {
        return Objects.hash(applianceId, parameters);
    }

    public static final class Builder {

        private String applianceId;
        private final Map<String, Object> parameters = new LinkedHashMap<>();

        public Builder applianceId(String applianceId) {
            this.applianceId = applianceId;
            return this;
        }

        public Builder parameter(String name, Object value) {
            String validatedName = Validation.requireText(name, "parameter name");
            if (value == null) {
                throw new IllegalArgumentException("parameter value is required");
            }
            parameters.put(validatedName, value);
            return this;
        }

        public Builder parameters(Map<String, Object> parameters) {
            if (parameters == null) {
                throw new IllegalArgumentException("parameters must not be null");
            }
            parameters.forEach(this::parameter);
            return this;
        }

        public ConfigurationRequest build() {
            this.applianceId = Validation.requireText(applianceId, "applianceId");
            return new ConfigurationRequest(this);
        }
    }
}
