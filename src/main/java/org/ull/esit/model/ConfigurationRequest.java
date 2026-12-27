package org.ull.esit.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable request describing a configuration change for one appliance.
 *
 * <p>The appliance identifier is required. Configuration parameters are stored in an
 * insertion-ordered, unmodifiable map. Equality and hash code are value-based across the
 * appliance identifier and parameters.</p>
 */
public final class ConfigurationRequest {

    private final String applianceId;
    private final Map<String, Object> parameters;

    private ConfigurationRequest(Builder builder) {
        this.applianceId = builder.applianceId;
        this.parameters = Collections.unmodifiableMap(new LinkedHashMap<>(builder.parameters));
    }

    /**
     * Returns the target appliance identifier.
     *
     * @return the appliance identifier
     */
    public String applianceId() {
        return applianceId;
    }

    /**
     * Returns the requested configuration parameters.
     *
     * @return an unmodifiable, insertion-ordered parameter map
     */
    public Map<String, Object> parameters() {
        return parameters;
    }

    /**
     * Compares this configuration request with another object by value.
     *
     * @param other the object to compare with
     * @return {@code true} if {@code other} is a {@code ConfigurationRequest} with the
     *         same appliance identifier and parameters
     */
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

    /**
     * Returns a hash code consistent with {@link #equals(Object)}.
     *
     * @return the hash code of the appliance identifier and parameters
     */
    @Override
    public int hashCode() {
        return Objects.hash(applianceId, parameters);
    }

    /**
     * Mutable builder for {@link ConfigurationRequest}. The appliance identifier is
     * validated by {@link #build()}, which produces an immutable request.
     */
    public static final class Builder {

        private String applianceId;
        private final Map<String, Object> parameters = new LinkedHashMap<>();

        /**
         * Sets the required target appliance identifier.
         *
         * @param applianceId the appliance identifier
         * @return this builder
         */
        public Builder applianceId(String applianceId) {
            this.applianceId = applianceId;
            return this;
        }

        /**
         * Adds or replaces one configuration parameter.
         *
         * @param name  the non-blank parameter name
         * @param value the non-null parameter value
         * @return this builder
         * @throws IllegalArgumentException if {@code name} is {@code null} or blank, or
         *                                  {@code value} is {@code null}
         */
        public Builder parameter(String name, Object value) {
            String validatedName = Validation.requireText(name, "parameter name");
            if (value == null) {
                throw new IllegalArgumentException("parameter value is required");
            }
            parameters.put(validatedName, value);
            return this;
        }

        /**
         * Adds all entries from the supplied parameter map.
         *
         * @param parameters parameter names and values; must not be {@code null}
         * @return this builder
         * @throws IllegalArgumentException if the map is {@code null} or any entry has a
         *                                  {@code null}/blank name or a {@code null} value
         */
        public Builder parameters(Map<String, Object> parameters) {
            if (parameters == null) {
                throw new IllegalArgumentException("parameters must not be null");
            }
            parameters.forEach(this::parameter);
            return this;
        }

        /**
         * Validates the accumulated fields and builds an immutable configuration request.
         *
         * @return a new {@link ConfigurationRequest}
         * @throws IllegalArgumentException if the appliance identifier is {@code null} or
         *                                  blank
         */
        public ConfigurationRequest build() {
            this.applianceId = Validation.requireText(applianceId, "applianceId");
            return new ConfigurationRequest(this);
        }
    }
}
