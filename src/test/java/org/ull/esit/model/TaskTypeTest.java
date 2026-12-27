package org.ull.esit.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies task type parsing and parameter validation rules.
 */
class TaskTypeTest {

    @Test
    void acceptsValidParametersForEveryTaskType() {
        assertDoesNotThrow(() -> TaskType.START_AT_LEVEL.validate(
                new TaskParameters(30, 4, null, null, null)));
        assertDoesNotThrow(() -> TaskType.BAKE_AT_TEMPERATURE.validate(
                new TaskParameters(30, null, 180.0, null, null)));
        assertDoesNotThrow(() -> TaskType.START_PROGRAM.validate(
                new TaskParameters(30, null, null, "normal", null)));
        assertDoesNotThrow(() -> TaskType.SUPER_COOL.validate(
                new TaskParameters(15, null, null, null, null)));
        assertDoesNotThrow(() -> TaskType.KEEP_WARM.validate(
                new TaskParameters(20, null, 60.0, null, null)));
        assertDoesNotThrow(() -> TaskType.PREHEAT.validate(
                new TaskParameters(null, null, 180.0, null, null)));
        assertDoesNotThrow(() -> TaskType.DELAYED_START.validate(
                new TaskParameters(15, null, null, null, 5)));
        assertDoesNotThrow(() -> TaskType.AUTO_SHUTOFF.validate(
                new TaskParameters(10, null, null, null, null)));
        assertDoesNotThrow(() -> TaskType.DEFROST.validate(
                new TaskParameters(20, null, null, null, null)));
        assertDoesNotThrow(() -> TaskType.ECO_MODE.validate(
                new TaskParameters(30, null, null, null, null)));
    }

    @Test
    void rejectsMissingOutOfRangeAndUnexpectedFields() {
        assertThrows(IllegalArgumentException.class, () -> TaskType.START_AT_LEVEL.validate(
                new TaskParameters(30, null, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> TaskType.START_AT_LEVEL.validate(
                new TaskParameters(30, 6, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> TaskType.BAKE_AT_TEMPERATURE.validate(
                new TaskParameters(30, null, Double.NaN, null, null)));
        assertThrows(IllegalArgumentException.class, () -> TaskType.START_PROGRAM.validate(
                new TaskParameters(30, null, null, "FAST", null)));
        assertThrows(IllegalArgumentException.class, () -> TaskType.PREHEAT.validate(
                new TaskParameters(30, null, 180.0, null, null)));
        assertThrows(IllegalArgumentException.class, () -> TaskType.DELAYED_START.validate(
                new TaskParameters(15, null, null, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> TaskType.ECO_MODE.validate(null));
    }

    @Test
    void canonicalizesProgramAndParsesCaseInsensitively() {
        TaskParameters parameters = new TaskParameters(30, null, null, " normal ", null);
        assertEquals("NORMAL", parameters.program());
        assertEquals(TaskType.START_AT_LEVEL, TaskType.parse("start_at_level"));
        assertEquals(TaskStatus.COMPLETED, TaskStatus.parse("completed"));
        assertEquals(ApplianceCapability.USAGE_TRACKING,
                ApplianceCapability.parse("usage_tracking"));
    }
}
