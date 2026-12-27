package org.ull.esit.appliances;

import org.ull.esit.model.OperatingState;

import java.time.Instant;
import java.util.List;

/**
 * Definition of a synthetic appliance and its deterministic telemetry profile.
 *
 * <p>Each call to {@link #nextReading(Instant)} advances through a fixed cycle of
 * temperature, power usage and operating state values. The deterministic cycles keep
 * demos repeatable while still producing visibly changing data in the dashboard.</p>
 */
public final class SimulatedAppliance {

    private final String id;
    private final String name;
    private final String type;
    private final String manufacturer;
    private final String model;
    private final String networkAddress;
    private final List<String> sensors;
    private final List<Double> temperatures;
    private final List<Double> powerUsages;
    private final List<OperatingState> operatingStates;
    private int nextIndex;

    private SimulatedAppliance(
            String id,
            String name,
            String type,
            String manufacturer,
            String model,
            String networkAddress,
            List<String> sensors,
            List<Double> temperatures,
            List<Double> powerUsages,
            List<OperatingState> operatingStates) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.manufacturer = manufacturer;
        this.model = model;
        this.networkAddress = networkAddress;
        this.sensors = List.copyOf(sensors);
        this.temperatures = List.copyOf(temperatures);
        this.powerUsages = List.copyOf(powerUsages);
        this.operatingStates = List.copyOf(operatingStates);
    }

    /**
     * Creates a refrigerator profile with slowly varying temperature and compressor power.
     *
     * @return a simulated refrigerator
     */
    public static SimulatedAppliance fridge() {
        return new SimulatedAppliance(
                "fridge-1",
                "Kitchen fridge",
                "refrigerator",
                "Acme",
                "Cool-100",
                "192.168.1.10",
                List.of("temperature", "power"),
                List.of(3.8, 4.0, 4.2, 4.4, 4.6, 4.7, 4.5, 4.2, 3.9, 3.7, 3.6, 3.7),
                List.of(112.0, 116.0, 120.0, 124.0, 128.0, 132.0, 118.0, 104.0,
                        94.0, 88.0, 86.0, 98.0),
                List.of(
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.STANDBY,
                        OperatingState.STANDBY,
                        OperatingState.STANDBY,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON));
    }

    /**
     * Creates an oven profile with heating, holding and cooling phases.
     *
     * @return a simulated oven
     */
    public static SimulatedAppliance oven() {
        return new SimulatedAppliance(
                "oven-1",
                "Built-in oven",
                "oven",
                "Acme",
                "Bake-2000",
                "192.168.1.11",
                List.of("temperature", "power"),
                List.of(30.0, 65.0, 115.0, 165.0, 205.0, 220.0, 215.0, 190.0,
                        145.0, 95.0, 55.0, 34.0),
                List.of(0.0, 2100.0, 2100.0, 2080.0, 2050.0, 820.0, 760.0, 310.0,
                        140.0, 70.0, 0.0, 0.0),
                List.of(
                        OperatingState.OFF,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.STANDBY,
                        OperatingState.STANDBY,
                        OperatingState.STANDBY,
                        OperatingState.OFF,
                        OperatingState.OFF,
                        OperatingState.OFF));
    }

    /**
     * Creates a dishwasher profile with wash-cycle heating and pump power phases.
     *
     * @return a simulated dishwasher
     */
    public static SimulatedAppliance dishwasher() {
        return new SimulatedAppliance(
                "dishwasher-1",
                "Dishwasher",
                "dishwasher",
                "Acme",
                "Clean-300",
                "192.168.1.12",
                List.of("temperature", "power"),
                List.of(22.0, 26.0, 38.0, 52.0, 60.0, 62.0, 58.0, 50.0,
                        40.0, 30.0, 24.0, 22.0),
                List.of(0.0, 160.0, 1680.0, 1740.0, 1700.0, 480.0, 360.0, 290.0,
                        140.0, 50.0, 0.0, 0.0),
                List.of(
                        OperatingState.OFF,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.ON,
                        OperatingState.STANDBY,
                        OperatingState.STANDBY,
                        OperatingState.STANDBY,
                        OperatingState.OFF,
                        OperatingState.OFF));
    }

    /**
     * Returns the appliance identifier.
     *
     * @return the identifier
     */
    public String id() {
        return id;
    }

    /**
     * Returns the appliance name.
     *
     * @return the name
     */
    public String name() {
        return name;
    }

    /**
     * Returns the appliance type.
     *
     * @return the type
     */
    public String type() {
        return type;
    }

    /**
     * Returns the manufacturer name.
     *
     * @return the manufacturer
     */
    public String manufacturer() {
        return manufacturer;
    }

    /**
     * Returns the model name.
     *
     * @return the model
     */
    public String model() {
        return model;
    }

    /**
     * Returns the network address advertised by the simulated appliance.
     *
     * @return the network address
     */
    public String networkAddress() {
        return networkAddress;
    }

    /**
     * Returns the sensor names advertised during registration.
     *
     * @return an unmodifiable list of sensor names
     */
    public List<String> sensors() {
        return sensors;
    }

    /**
     * Generates the next reading in this appliance's profile cycle.
     *
     * @param timestamp timestamp to attach to the reading; must not be {@code null}
     * @return a new simulated reading
     * @throws IllegalArgumentException if {@code timestamp} is {@code null}
     */
    public SimulatedReading nextReading(Instant timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("timestamp is required");
        }
        int index = nextIndex;
        nextIndex = (nextIndex + 1) % temperatures.size();
        return new SimulatedReading(
                id,
                timestamp,
                temperatures.get(index),
                powerUsages.get(index),
                operatingStates.get(index));
    }
}
