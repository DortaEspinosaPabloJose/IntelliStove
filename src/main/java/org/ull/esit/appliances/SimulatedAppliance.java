package org.ull.esit.appliances;

import org.ull.esit.model.ApplianceCapability;
import org.ull.esit.model.OperatingState;
import org.ull.esit.model.TaskParameters;
import org.ull.esit.model.TaskType;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Definition of a synthetic appliance, its deterministic telemetry profile and simulated
 * task behavior.
 *
 * <p>Without an active task, each call to {@link #nextReading(Instant)} reports the
 * appliance's idle state. Fridge and dishwasher profiles advance through a fixed cycle of
 * temperature, power usage and operating state values. Oven and stove profiles stay
 * {@link OperatingState#OFF} at ambient temperature and zero power until a task is
 * active. The deterministic behavior keeps demos repeatable. When a task is active its
 * parameters override the normal reading with a simplified physical effect such as
 * heating toward a target or reducing power.</p>
 */
public final class SimulatedAppliance {

    private final String id;
    private final String name;
    private final String type;
    private final String manufacturer;
    private final String model;
    private final String networkAddress;
    private final List<String> sensors;
    private final List<ApplianceCapability> capabilities;
    private final boolean offByDefault;
    private final List<Double> temperatures;
    private final List<Double> powerUsages;
    private final List<OperatingState> operatingStates;
    private int nextIndex;
    private Double lastTemperature;
    private TaskType activeTaskType;
    private TaskParameters activeTaskParameters;
    private Instant activeTaskStartedAt;
    private double initialTaskTemperature;
    private double taskTemperature;

    private SimulatedAppliance(
            String id,
            String name,
            String type,
            String manufacturer,
            String model,
            String networkAddress,
            List<String> sensors,
            List<ApplianceCapability> capabilities,
            boolean offByDefault,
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
        this.capabilities = List.copyOf(capabilities);
        this.offByDefault = offByDefault;
        this.temperatures = List.copyOf(temperatures);
        this.powerUsages = List.copyOf(powerUsages);
        this.operatingStates = List.copyOf(operatingStates);
    }

    /**
     * Creates a refrigerator profile with slowly varying temperature, compressor power
     * and cooling, defrost, eco and scheduling capabilities.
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
                List.of(
                        ApplianceCapability.USAGE_TRACKING,
                        ApplianceCapability.SUPER_COOL,
                        ApplianceCapability.DEFROST,
                        ApplianceCapability.ECO_MODE,
                        ApplianceCapability.AUTO_SHUTOFF,
                        ApplianceCapability.DELAYED_START),
                false,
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
     * Creates an oven profile that remains off until a task runs, with baking, holding,
     * preheating, eco and scheduling capabilities.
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
                List.of(
                        ApplianceCapability.USAGE_TRACKING,
                        ApplianceCapability.BAKE_AT_TEMPERATURE,
                        ApplianceCapability.KEEP_WARM,
                        ApplianceCapability.PREHEAT,
                        ApplianceCapability.AUTO_SHUTOFF,
                        ApplianceCapability.DELAYED_START,
                        ApplianceCapability.ECO_MODE),
                true,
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
     * Creates a dishwasher profile with wash-cycle heating, pump power and program, eco
     * and scheduling capabilities.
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
                List.of(
                        ApplianceCapability.USAGE_TRACKING,
                        ApplianceCapability.START_PROGRAM,
                        ApplianceCapability.ECO_MODE,
                        ApplianceCapability.DELAYED_START,
                        ApplianceCapability.AUTO_SHUTOFF),
                false,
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
     * Creates a stove profile that remains off until a task runs, with level-based
     * heating, warm-holding, preheat, eco and scheduling capabilities.
     *
     * @return a simulated stove
     */
    public static SimulatedAppliance stove() {
        return new SimulatedAppliance(
                "stove-1",
                "Kitchen stove",
                "stove",
                "Acme",
                "Cook-500",
                "192.168.1.13",
                List.of("temperature", "power"),
                List.of(
                        ApplianceCapability.USAGE_TRACKING,
                        ApplianceCapability.START_AT_LEVEL,
                        ApplianceCapability.KEEP_WARM,
                        ApplianceCapability.PREHEAT,
                        ApplianceCapability.AUTO_SHUTOFF,
                        ApplianceCapability.DELAYED_START,
                        ApplianceCapability.ECO_MODE),
                true,
                List.of(24.0, 28.0, 40.0, 58.0, 76.0, 88.0, 82.0, 68.0,
                        50.0, 36.0, 27.0, 24.0),
                List.of(0.0, 180.0, 620.0, 980.0, 1260.0, 1400.0, 1180.0, 760.0,
                        420.0, 180.0, 0.0, 0.0),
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
     * Returns the capabilities advertised during registration.
     *
     * @return an unmodifiable list of controller capabilities
     */
    public List<ApplianceCapability> capabilities() {
        return capabilities;
    }

    /**
     * Activates a simulated task effect on the appliance.
     *
     * @param type      task type to execute
     * @param parameters validated task parameters
     * @param startedAt instant at which execution started
     * @throws IllegalArgumentException if an argument is missing or the parameters are
     *                                  invalid for the task type
     */
    public void beginTask(TaskType type, TaskParameters parameters, Instant startedAt) {
        if (type == null) {
            throw new IllegalArgumentException("type is required");
        }
        if (startedAt == null) {
            throw new IllegalArgumentException("startedAt is required");
        }
        type.validate(parameters);
        this.activeTaskType = type;
        this.activeTaskParameters = parameters;
        this.activeTaskStartedAt = startedAt;
        this.initialTaskTemperature = lastTemperature == null
                ? temperatures.get(nextIndex)
                : lastTemperature;
        this.taskTemperature = initialTaskTemperature;
    }

    /**
     * Clears any active simulated task so subsequent readings use the normal profile.
     */
    public void clearTask() {
        this.activeTaskType = null;
        this.activeTaskParameters = null;
        this.activeTaskStartedAt = null;
    }

    /**
     * Returns whether a simulated task is currently active.
     *
     * @return {@code true} when task effects override the normal telemetry cycle
     */
    public boolean hasActiveTask() {
        return activeTaskType != null;
    }

    /**
     * Returns whether the active simulated task has reached its completion condition at
     * the supplied instant.
     *
     * <p>Timer-based tasks complete when their configured duration has elapsed.
     * {@link TaskType#PREHEAT} completes when the simulated temperature reaches the
     * configured target. A missing active task never completes.</p>
     *
     * @param timestamp current simulation instant
     * @return {@code true} when the controller should report the task as completed
     */
    public boolean isTaskComplete(Instant timestamp) {
        if (activeTaskType == null || timestamp == null) {
            return false;
        }
        if (activeTaskType == TaskType.PREHEAT) {
            return taskTemperature >= activeTaskParameters.targetTemperature() - 2.0;
        }
        long elapsedSeconds = Math.max(
                0, Duration.between(activeTaskStartedAt, timestamp).toSeconds());
        return elapsedSeconds >= taskDurationSeconds();
    }

    /**
     * Generates the next reading from the normal profile or the active task effect.
     *
     * @param timestamp timestamp to attach to the reading; must not be {@code null}
     * @return a new simulated reading
     * @throws IllegalArgumentException if {@code timestamp} is {@code null}
     */
    public SimulatedReading nextReading(Instant timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("timestamp is required");
        }
        SimulatedReading reading = activeTaskType == null
                ? nextNormalReading(timestamp)
                : nextTaskReading(timestamp);
        lastTemperature = reading.temperature();
        return reading;
    }

    private SimulatedReading nextNormalReading(Instant timestamp) {
        if (offByDefault) {
            return reading(timestamp, temperatures.getFirst(), 0.0, OperatingState.OFF);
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

    private SimulatedReading nextTaskReading(Instant timestamp) {
        TaskParameters parameters = activeTaskParameters;
        double elapsedSeconds = Math.max(
                0.0, Duration.between(activeTaskStartedAt, timestamp).toMillis() / 1_000.0);
        return switch (activeTaskType) {
            case START_AT_LEVEL -> levelReading(timestamp, parameters, elapsedSeconds);
            case BAKE_AT_TEMPERATURE -> bakeReading(timestamp, parameters, elapsedSeconds);
            case START_PROGRAM -> programReading(timestamp, parameters, elapsedSeconds);
            case SUPER_COOL -> superCoolReading(timestamp, elapsedSeconds);
            case KEEP_WARM -> keepWarmReading(timestamp, parameters, elapsedSeconds);
            case PREHEAT -> preheatReading(timestamp, parameters, elapsedSeconds);
            case DELAYED_START -> delayedStartReading(timestamp, parameters, elapsedSeconds);
            case AUTO_SHUTOFF -> nextNormalReading(timestamp);
            case DEFROST -> defrostReading(timestamp, elapsedSeconds);
            case ECO_MODE -> ecoReading(timestamp);
        };
    }

    private SimulatedReading levelReading(
            Instant timestamp, TaskParameters parameters, double elapsedSeconds) {
        double target = 40.0 + parameters.level() * 20.0;
        taskTemperature = ramp(taskTemperature, target, elapsedSeconds, 15.0);
        double power = taskTemperature >= target - 1.0
                ? 250.0 + parameters.level() * 60.0
                : 350.0 + parameters.level() * 280.0;
        return reading(timestamp, taskTemperature, power, OperatingState.ON);
    }

    private SimulatedReading bakeReading(
            Instant timestamp, TaskParameters parameters, double elapsedSeconds) {
        double target = parameters.targetTemperature();
        taskTemperature = ramp(taskTemperature, target, elapsedSeconds, 20.0);
        double power = taskTemperature >= target - 1.0 ? 650.0 : 2_000.0;
        return reading(timestamp, taskTemperature, power, OperatingState.ON);
    }

    private SimulatedReading programReading(
            Instant timestamp, TaskParameters parameters, double elapsedSeconds) {
        double target = switch (parameters.program()) {
            case "ECO" -> 55.0;
            case "INTENSE" -> 75.0;
            default -> 65.0;
        };
        double heatingPower = switch (parameters.program()) {
            case "ECO" -> 900.0;
            case "INTENSE" -> 1_900.0;
            default -> 1_400.0;
        };
        taskTemperature = ramp(taskTemperature, target, elapsedSeconds, 15.0);
        double power = taskTemperature >= target - 1.0 ? heatingPower * 0.3 : heatingPower;
        return reading(timestamp, taskTemperature, power, OperatingState.ON);
    }

    private SimulatedReading superCoolReading(Instant timestamp, double elapsedSeconds) {
        double target = 1.5;
        taskTemperature = ramp(taskTemperature, target, elapsedSeconds, 15.0);
        double power = taskTemperature <= target + 0.5 ? 120.0 : 320.0;
        return reading(timestamp, taskTemperature, power, OperatingState.ON);
    }

    private SimulatedReading keepWarmReading(
            Instant timestamp, TaskParameters parameters, double elapsedSeconds) {
        double target = parameters.targetTemperature();
        taskTemperature = ramp(taskTemperature, target, elapsedSeconds, 15.0);
        return reading(timestamp, taskTemperature, 350.0, OperatingState.ON);
    }

    private SimulatedReading preheatReading(
            Instant timestamp, TaskParameters parameters, double elapsedSeconds) {
        double target = parameters.targetTemperature();
        taskTemperature = ramp(taskTemperature, target, elapsedSeconds, 15.0);
        return reading(timestamp, taskTemperature, 2_000.0, OperatingState.ON);
    }

    private SimulatedReading delayedStartReading(
            Instant timestamp, TaskParameters parameters, double elapsedSeconds) {
        double delaySeconds = parameters.delayMinutes() * 60.0;
        if (elapsedSeconds < delaySeconds) {
            return reading(timestamp, initialTaskTemperature, 0.0, OperatingState.OFF);
        }
        double target = defaultRunTarget();
        taskTemperature = ramp(
                initialTaskTemperature, target, elapsedSeconds - delaySeconds, 20.0);
        double power = taskTemperature >= target - 1.0 ? 300.0 : 1_100.0;
        return reading(timestamp, taskTemperature, power, OperatingState.ON);
    }

    private SimulatedReading defrostReading(Instant timestamp, double elapsedSeconds) {
        double target = 9.0;
        taskTemperature = ramp(taskTemperature, target, elapsedSeconds, 20.0);
        return reading(timestamp, taskTemperature, 150.0, OperatingState.ON);
    }

    private SimulatedReading ecoReading(Instant timestamp) {
        int index = nextIndex;
        nextIndex = (nextIndex + 1) % temperatures.size();
        OperatingState state = operatingStates.get(index) == OperatingState.OFF
                ? OperatingState.STANDBY
                : operatingStates.get(index);
        return reading(
                timestamp,
                temperatures.get(index),
                roundOneDecimal(powerUsages.get(index) * 0.5),
                state);
    }

    private double defaultRunTarget() {
        return switch (type) {
            case "refrigerator" -> 4.0;
            case "oven" -> 180.0;
            case "dishwasher" -> 60.0;
            default -> 100.0;
        };
    }

    private long taskDurationSeconds() {
        long minutes = activeTaskParameters.durationMinutes() == null
                ? 0
                : activeTaskParameters.durationMinutes();
        if (activeTaskType == TaskType.DELAYED_START
                && activeTaskParameters.delayMinutes() != null) {
            minutes += activeTaskParameters.delayMinutes();
        }
        return minutes * 60L;
    }

    private double ramp(double initial, double target, double elapsedSeconds, double rampSeconds) {
        double progress = Math.min(1.0, Math.max(0.0, elapsedSeconds / rampSeconds));
        return roundOneDecimal(initial + (target - initial) * progress);
    }

    private static double roundOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private SimulatedReading reading(
            Instant timestamp, double temperature, double powerUsage, OperatingState state) {
        return new SimulatedReading(
                id, timestamp, roundOneDecimal(temperature), roundOneDecimal(powerUsage), state);
    }
}
