package org.ull.esit.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

/**
 * Automatic task types supported by the central server and showcase controllers.
 *
 * <p>Each task type corresponds to one {@link ApplianceCapability}. The enum owns the
 * validation rules for task parameters so that the HTTP API, service layer and tests use
 * one definition of valid input.</p>
 */
public enum TaskType {

    /** Runs the appliance at a selected level for a duration. */
    START_AT_LEVEL(ApplianceCapability.START_AT_LEVEL) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, true, false, false, false);
            requireIntegerRange(parameters.level(), "level", 1, 5);
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    },

    /** Heats the appliance to a target temperature and holds it for a duration. */
    BAKE_AT_TEMPERATURE(ApplianceCapability.BAKE_AT_TEMPERATURE) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, false, true, false, false);
            requireDoubleRange(parameters.targetTemperature(), "targetTemperature", 40.0, 300.0);
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    },

    /** Runs a named appliance program for a duration. */
    START_PROGRAM(ApplianceCapability.START_PROGRAM) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, false, false, true, false);
            requireProgram(parameters.program());
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    },

    /** Runs an intensive cooling cycle for a duration. */
    SUPER_COOL(ApplianceCapability.SUPER_COOL) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, false, false, false, false);
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    },

    /** Holds the appliance at a warm target temperature for a duration. */
    KEEP_WARM(ApplianceCapability.KEEP_WARM) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, false, true, false, false);
            requireDoubleRange(parameters.targetTemperature(), "targetTemperature", 30.0, 100.0);
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    },

    /** Heats the appliance to a target temperature, completing when the target is reached. */
    PREHEAT(ApplianceCapability.PREHEAT) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, false, false, true, false, false);
            requireDoubleRange(parameters.targetTemperature(), "targetTemperature", 40.0, 300.0);
        }
    },

    /** Starts the appliance after a delay and runs it for a duration. */
    DELAYED_START(ApplianceCapability.DELAYED_START) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, false, false, false, true);
            requireIntegerRange(parameters.delayMinutes(), "delayMinutes", 1, MAX_DURATION_MINUTES);
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    },

    /** Turns the appliance off after a duration. */
    AUTO_SHUTOFF(ApplianceCapability.AUTO_SHUTOFF) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, false, false, false, false);
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    },

    /** Runs a defrost cycle for a duration. */
    DEFROST(ApplianceCapability.DEFROST) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, false, false, false, false);
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    },

    /** Runs the appliance in a reduced-power mode for a duration. */
    ECO_MODE(ApplianceCapability.ECO_MODE) {
        @Override
        public void validate(TaskParameters parameters) {
            rejectUnexpected(parameters, true, false, false, false, false);
            requireIntegerRange(parameters.durationMinutes(), "durationMinutes", 1, MAX_DURATION_MINUTES);
        }
    };

    private static final int MAX_DURATION_MINUTES = 1_440;
    private static final Set<String> PROGRAMS = Set.of("ECO", "NORMAL", "INTENSE");

    private final ApplianceCapability capability;

    TaskType(ApplianceCapability capability) {
        this.capability = capability;
    }

    /**
     * Returns the capability an appliance must advertise to accept this task type.
     *
     * @return the required appliance capability
     */
    public ApplianceCapability capability() {
        return capability;
    }

    /**
     * Parses a task type name case-insensitively.
     *
     * @param value the task type name
     * @return the matching task type
     * @throws IllegalArgumentException if the value is missing, blank or unknown
     */
    public static TaskType parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("type is required");
        }
        try {
            return TaskType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "type must be one of " + Arrays.toString(TaskType.values()), exception);
        }
    }

    /**
     * Validates task parameters for this task type.
     *
     * @param parameters the parameters to validate; must not be {@code null}
     * @throws IllegalArgumentException if a required field is missing, a value is outside
     *                                  its allowed range, or an irrelevant field is set
     */
    public abstract void validate(TaskParameters parameters);

    /**
     * Rejects parameters that are not relevant to the task type being validated.
     */
    private static void rejectUnexpected(
            TaskParameters parameters,
            boolean allowDuration,
            boolean allowLevel,
            boolean allowTarget,
            boolean allowProgram,
            boolean allowDelay) {
        if (parameters == null) {
            throw new IllegalArgumentException("parameters are required");
        }
        rejectIfPresent(allowDuration, parameters.durationMinutes(), "durationMinutes");
        rejectIfPresent(allowLevel, parameters.level(), "level");
        rejectIfPresent(allowTarget, parameters.targetTemperature(), "targetTemperature");
        rejectIfPresent(allowProgram, parameters.program(), "program");
        rejectIfPresent(allowDelay, parameters.delayMinutes(), "delayMinutes");
    }

    private static void rejectIfPresent(boolean allowed, Object value, String field) {
        if (!allowed && value != null) {
            throw new IllegalArgumentException(field + " is not supported for this task type");
        }
    }

    private static int requireIntegerRange(Integer value, String field, int minimum, int maximum) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(
                    field + " must be between " + minimum + " and " + maximum);
        }
        return value;
    }

    private static double requireDoubleRange(Double value, String field, double minimum, double maximum) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (!Double.isFinite(value) || value < minimum || value > maximum) {
            throw new IllegalArgumentException(
                    field + " must be a finite number between " + minimum + " and " + maximum);
        }
        return value;
    }

    private static void requireProgram(String program) {
        if (program == null || program.isBlank()) {
            throw new IllegalArgumentException("program is required");
        }
        if (!PROGRAMS.contains(program)) {
            throw new IllegalArgumentException("program must be one of ECO, NORMAL, INTENSE");
        }
    }
}
