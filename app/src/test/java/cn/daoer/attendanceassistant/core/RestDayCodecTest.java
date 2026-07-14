package cn.daoer.attendanceassistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class RestDayCodecTest {
    @Test
    public void datesEncodeSortedAndRoundTripAcrossLeapDay() {
        Set<Integer> values = new HashSet<>(Arrays.asList(
                JitteredOccurrencePolicy.dateKey(LocalDate.of(2028, 2, 29)),
                JitteredOccurrencePolicy.dateKey(LocalDate.of(2026, 7, 14)),
                JitteredOccurrencePolicy.dateKey(LocalDate.of(2027, 1, 1))
        ));

        String encoded = RestDayCodec.encode(values);
        assertEquals("2026195;2027001;2028060", encoded);
        assertEquals(values, RestDayCodec.decode(encoded));
    }

    @Test
    public void emptyCalendarDoesNotInventWeekendRules() {
        assertTrue(RestDayCodec.decode("").isEmpty());
        assertEquals("", RestDayCodec.encode(new HashSet<>()));
    }

    @Test
    public void invalidOrDuplicateTokensFailClosed() {
        assertThrows(IllegalArgumentException.class,
                () -> RestDayCodec.encode(null));
        assertThrows(IllegalArgumentException.class,
                () -> RestDayCodec.decode(null));
        assertThrows(IllegalArgumentException.class,
                () -> RestDayCodec.decode("2026195;bad"));
        assertThrows(IllegalArgumentException.class,
                () -> RestDayCodec.decode("2026367"));
        assertThrows(IllegalArgumentException.class,
                () -> RestDayCodec.decode("2026195;2026195"));
    }

    @Test
    public void snapshotDistinguishesEmptyFromInvalidStorage() {
        RestDaySnapshot empty = RestDayPersistencePolicy.restore("");
        RestDaySnapshot invalid = RestDayPersistencePolicy.restore("2026195;broken");
        RestDaySnapshot missing = RestDayPersistencePolicy.restore(null);

        assertTrue(empty.isValid());
        assertTrue(empty.getDateKeys().isEmpty());
        assertFalse(invalid.isValid());
        assertTrue(invalid.getDateKeys().isEmpty());
        assertFalse(missing.isValid());
    }

    @Test
    public void checksumDetectsParseableTruncationOrReplacement() {
        String encoded = "2026195;2026200";
        long checksum = RestDayIntegrityPolicy.checksum(encoded);

        assertTrue(RestDayIntegrityPolicy.matches(encoded, checksum));
        assertFalse(RestDayIntegrityPolicy.matches("2026195", checksum));
        assertFalse(RestDayIntegrityPolicy.matches("2026195;2026201", checksum));
        assertFalse(RestDayIntegrityPolicy.matches(null, checksum));
    }
}
