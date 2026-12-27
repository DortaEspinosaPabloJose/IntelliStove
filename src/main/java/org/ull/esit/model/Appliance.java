package org.ull.esit.model;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable metadata describing an appliance registered with the central server.
 *
 * <p>The identifier, name and type are required. Manufacturer, model, network address,
 * sensors and capabilities are optional. Sensor and capability sets preserve insertion
 * order and are exposed as unmodifiable views. Equality and hash code are value-based
 * across all fields.</p>
 */
public final class Appliance {

    private final String id;
    private final String name;
    private final String type;
    private final String manufacturer;
    private final String model;
    private final String networkAddress;
    private final Set<String> sensors;
    private final Set<ApplianceCapability> capabilities;

    private Appliance(Builder builder) {
        this.id = builder.id;
        this.name = builder.name;
        this.type = builder.type;
        this.manufacturer = builder.manufacturer;
        this.model = builder.model;
        this.networkAddress = builder.networkAddress;
        this.sensors = Collections.unmodifiableSet(new LinkedHashSet<>(builder.sensors));
        this.capabilities = Collections.unmodifiableSet(new LinkedHashSet<>(builder.capabilities));
    }

    /**
     * Returns the unique appliance identifier.
     *
     * @return the appliance identifier
     */
    public String id() {
        return id;
    }

    /**
     * Returns the human-readable appliance name.
     *
     * @return the appliance name
     */
    public String name() {
        return name;
    }

    /**
     * Returns the appliance category.
     *
     * @return the appliance type
     */
    public String type() {
        return type;
    }

    /**
     * Returns the optional manufacturer name.
     *
     * @return the manufacturer, or {@code null} when not provided
     */
    public String manufacturer() {
        return manufacturer;
    }

    /**
     * Returns the optional model name.
     *
     * @return the model, or {@code null} when not provided
     */
    public String model() {
        return model;
    }

    /**
     * Returns the optional network address used by the appliance or its controller.
     *
     * @return the network address, or {@code null} when not provided
     */
    public String networkAddress() {
        return networkAddress;
    }

    /**
     * Returns the unmodifiable, insertion-ordered set of sensor names.
     *
     * @return the appliance's sensors; never {@code null}
     */
    public Set<String> sensors() {
        return sensors;
    }

    /**
     * Returns the unmodifiable, insertion-ordered set of controller capabilities.
     *
     * @return the appliance's capabilities; never {@code null}
     */
    public Set<ApplianceCapability> capabilities() {
        return capabilities;
    }

    /**
     * Returns whether the appliance advertises the supplied capability.
     *
     * @param capability the capability to check
     * @return {@code true} when the capability is present
     */
    public boolean hasCapability(ApplianceCapability capability) {
        return capabilities.contains(capability);
    }

    /**
     * Compares this appliance with another object using all metadata fields.
     *
     * @param other the object to compare with
     * @return {@code true} if {@code other} is an {@code Appliance} with equal metadata
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Appliance appliance)) {
            return false;
        }
        return id.equals(appliance.id)
                && name.equals(appliance.name)
                && type.equals(appliance.type)
                && Objects.equals(manufacturer, appliance.manufacturer)
                && Objects.equals(model, appliance.model)
                && Objects.equals(networkAddress, appliance.networkAddress)
                && sensors.equals(appliance.sensors)
                && capabilities.equals(appliance.capabilities);
    }

    /**
     * Returns a hash code consistent with {@link #equals(Object)}.
     *
     * @return the hash code of all metadata fields
     */
    @Override
    public int hashCode() {
        return Objects.hash(
                id, name, type, manufacturer, model, networkAddress, sensors, capabilities);
    }

    /**
     * Mutable builder for {@link Appliance}. Required fields are validated by
     * {@link #build()}, which produces an immutable instance.
     */
    public static final class Builder {

        private String id;
        private String name;
        private String type;
        private String manufacturer;
        private String model;
        private String networkAddress;
        private final Set<String> sensors = new LinkedHashSet<>();
        private final Set<ApplianceCapability> capabilities = new LinkedHashSet<>();

        /**
         * Sets the required appliance identifier.
         *
         * @param id the unique appliance identifier
         * @return this builder
         */
        public Builder id(String id) {
            this.id = id;
            return this;
        }

        /**
         * Sets the required appliance name.
         *
         * @param name the appliance name
         * @return this builder
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the required appliance type.
         *
         * @param type the appliance category
         * @return this builder
         */
        public Builder type(String type) {
            this.type = type;
            return this;
        }

        /**
         * Sets the optional manufacturer.
         *
         * @param manufacturer the manufacturer, or {@code null} to omit it
         * @return this builder
         */
        public Builder manufacturer(String manufacturer) {
            this.manufacturer = manufacturer;
            return this;
        }

        /**
         * Sets the optional model.
         *
         * @param model the model, or {@code null} to omit it
         * @return this builder
         */
        public Builder model(String model) {
            this.model = model;
            return this;
        }

        /**
         * Sets the optional network address.
         *
         * @param networkAddress the network address, or {@code null} to omit it
         * @return this builder
         */
        public Builder networkAddress(String networkAddress) {
            this.networkAddress = networkAddress;
            return this;
        }

        /**
         * Adds one sensor name to the appliance.
         *
         * @param sensor the non-blank sensor name
         * @return this builder
         * @throws IllegalArgumentException if {@code sensor} is {@code null} or blank
         */
        public Builder addSensor(String sensor) {
            String validatedSensor = Validation.requireText(sensor, "sensor");
            sensors.add(validatedSensor);
            return this;
        }

        /**
         * Adds all sensor names from the supplied collection.
         *
         * @param sensors the sensor names to add; must not be {@code null}
         * @return this builder
         * @throws IllegalArgumentException if the collection is {@code null} or contains
         *                                  a {@code null} or blank sensor name
         */
        public Builder sensors(Collection<String> sensors) {
            if (sensors == null) {
                throw new IllegalArgumentException("sensors must not be null");
            }
            sensors.forEach(this::addSensor);
            return this;
        }

        /**
         * Adds one controller capability to the appliance.
         *
         * @param capability the capability to add; must not be {@code null}
         * @return this builder
         * @throws IllegalArgumentException if {@code capability} is {@code null}
         */
        public Builder addCapability(ApplianceCapability capability) {
            if (capability == null) {
                throw new IllegalArgumentException("capability is required");
            }
            capabilities.add(capability);
            return this;
        }

        /**
         * Adds all capabilities from the supplied collection.
         *
         * @param capabilities the capabilities to add; must not be {@code null} or contain
         *                     {@code null}
         * @return this builder
         * @throws IllegalArgumentException if the collection is {@code null} or contains
         *                                  {@code null}
         */
        public Builder capabilities(Collection<ApplianceCapability> capabilities) {
            if (capabilities == null) {
                throw new IllegalArgumentException("capabilities must not be null");
            }
            capabilities.forEach(this::addCapability);
            return this;
        }

        /**
         * Validates the accumulated fields and builds an immutable appliance.
         *
         * @return a new {@link Appliance}
         * @throws IllegalArgumentException if a required field is missing or blank, or an
         *                                  optional text field is blank when provided
         */
        public Appliance build() {
            this.id = Validation.requireText(id, "id");
            this.name = Validation.requireText(name, "name");
            this.type = Validation.requireText(type, "type");
            this.manufacturer = Validation.requireOptionalText(manufacturer, "manufacturer");
            this.model = Validation.requireOptionalText(model, "model");
            this.networkAddress = Validation.requireOptionalText(networkAddress, "networkAddress");
            return new Appliance(this);
        }
    }
}
