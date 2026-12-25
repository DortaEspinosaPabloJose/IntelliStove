package org.ull.esit.model;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public final class Appliance {

    private final String id;
    private final String name;
    private final String type;
    private final String manufacturer;
    private final String model;
    private final String networkAddress;
    private final Set<String> sensors;

    private Appliance(Builder builder) {
        this.id = builder.id;
        this.name = builder.name;
        this.type = builder.type;
        this.manufacturer = builder.manufacturer;
        this.model = builder.model;
        this.networkAddress = builder.networkAddress;
        this.sensors = Collections.unmodifiableSet(new LinkedHashSet<>(builder.sensors));
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String type() {
        return type;
    }

    public String manufacturer() {
        return manufacturer;
    }

    public String model() {
        return model;
    }

    public String networkAddress() {
        return networkAddress;
    }

    public Set<String> sensors() {
        return sensors;
    }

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
                && sensors.equals(appliance.sensors);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, type, manufacturer, model, networkAddress, sensors);
    }

    public static final class Builder {

        private String id;
        private String name;
        private String type;
        private String manufacturer;
        private String model;
        private String networkAddress;
        private final Set<String> sensors = new LinkedHashSet<>();

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder type(String type) {
            this.type = type;
            return this;
        }

        public Builder manufacturer(String manufacturer) {
            this.manufacturer = manufacturer;
            return this;
        }

        public Builder model(String model) {
            this.model = model;
            return this;
        }

        public Builder networkAddress(String networkAddress) {
            this.networkAddress = networkAddress;
            return this;
        }

        public Builder addSensor(String sensor) {
            String validatedSensor = Validation.requireText(sensor, "sensor");
            sensors.add(validatedSensor);
            return this;
        }

        public Builder sensors(Collection<String> sensors) {
            if (sensors == null) {
                throw new IllegalArgumentException("sensors must not be null");
            }
            sensors.forEach(this::addSensor);
            return this;
        }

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
