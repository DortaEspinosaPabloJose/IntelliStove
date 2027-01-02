package org.ull.esit.repository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Fixed-width ISO-8601 encoding for instants stored in SQLite text columns.
 *
 * <p>{@link Instant#toString()} omits trailing fractional digits, so lexicographic SQL
 * comparisons on raw instants can misorder values such as {@code 10:00:00Z} and
 * {@code 10:00:00.5Z}. Encoding every stored instant with a fixed nine-digit fraction keeps
 * lexicographic order identical to chronological order, while decoding still yields the
 * original {@link Instant} value.</p>
 */
final class Instants {

    private static final DateTimeFormatter STORAGE_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'")
                    .withZone(ZoneOffset.UTC);

    private Instants() {
    }

    /**
     * Encodes an instant for storage in a SQLite text column.
     *
     * @param instant the instant to encode; must not be {@code null}
     * @return a fixed-width UTC instant string
     */
    static String encode(Instant instant) {
        return STORAGE_FORMAT.format(instant);
    }

    /**
     * Decodes an instant previously stored by {@link #encode(Instant)}.
     *
     * @param value the stored instant string; may be {@code null}
     * @return the decoded instant, or {@code null} when {@code value} is {@code null}
     */
    static Instant decode(String value) {
        return value == null ? null : Instant.parse(value);
    }
}
