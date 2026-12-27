package org.ull.esit.model;

import java.util.Locale;

/**
 * Optional parameters supplied when creating an automatic appliance task.
 *
 * <p>Only the fields relevant to the selected {@link TaskType} should be populated.
 * {@link TaskType#validate(TaskParameters)} enforces the required fields, ranges and
 * absence of irrelevant fields. Program names are canonicalized to upper case.</p>
 *
 * @param durationMinutes   total task duration in minutes when required by the task type
 * @param level             selected power level for level-based tasks
 * @param targetTemperature target temperature in degrees Celsius for temperature tasks
 * @param program           selected program name for program-based tasks
 * @param delayMinutes      initial delay in minutes for delayed-start tasks
 */
public record TaskParameters(
        Integer durationMinutes,
        Integer level,
        Double targetTemperature,
        String program,
        Integer delayMinutes) {

    /**
     * Canonicalizes the optional program name to trimmed upper case.
     */
    public TaskParameters {
        if (program != null) {
            program = program.trim().toUpperCase(Locale.ROOT);
        }
    }
}
