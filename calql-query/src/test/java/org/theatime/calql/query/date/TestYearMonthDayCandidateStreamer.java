/*
 * Copyright 2026 Dai MIKURUBE
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.theatime.calql.query.date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Spliterator;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

public class TestYearMonthDayCandidateStreamer {
    @Test
    public void testIntersection() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(
                EitherYear.of(2024, 2022, 2023), EitherYear.of(2023, 2024, 2025),
                EitherMonth.of(3, 2, 1), EitherMonth.of(4, 3, 2),
                EitherDayOfMonth.of(31, 29, 28), EitherDayOfMonth.of(30, 29, 31));
        final LocalDate first = LocalDate.of(2023, 3, 29);
        final LocalDate second = LocalDate.of(2023, 3, 31);
        final LocalDate third = LocalDate.of(2024, 2, 29);
        final LocalDate fourth = LocalDate.of(2024, 3, 29);
        final LocalDate fifth = LocalDate.of(2024, 3, 31);
        assertEquals(List.of(first, second, third, fourth, fifth), candidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, Range.whole()));
        assertEquals(List.of(fifth, fourth, third, second, first), candidates(conjunction, Order.FROM_LATEST_TO_EARLIEST, Range.whole()));
    }

    @Test
    public void testEmptyIntersection() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherYear.of(2024), EitherMonth.of(2), EitherDayOfMonth.of(29));
        for (final Conjunction<LocalDate> empty : List.of(
                conjunction.with(EitherYear.of(2023), EitherYear.of(2023, 2024)),
                conjunction.with(EitherMonth.of(1), EitherMonth.of(1, 2)),
                conjunction.with(EitherDayOfMonth.of(28), EitherDayOfMonth.of(28, 29)),
                conjunction.with(EitherMonth.of()))) {
            assertTrue(YearMonthDayCandidateStreamer.of().isApplicableTo(empty, Order.FROM_EARLIEST_TO_LATEST));
            assertEquals(List.of(), candidates(empty, Order.FROM_EARLIEST_TO_LATEST, Range.whole()));
        }
    }

    @Test
    public void testOnlyInTheGivenRange() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(
                EitherYear.of(2023, 2024, 2025), EitherMonth.of(2, 3), EitherDayOfMonth.of(28, 29, 31));
        final LocalDate first = LocalDate.of(2024, 2, 29);
        final LocalDate last = LocalDate.of(2024, 3, 28);
        final Range<LocalDate> range = Range.between(first, last);
        assertEquals(List.of(first, last), candidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, range));
        assertEquals(List.of(last, first), candidates(conjunction, Order.FROM_LATEST_TO_EARLIEST, range));
        assertEquals(List.of(LocalDate.of(2023, 2, 28)), candidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, Range.atMost(LocalDate.of(2023, 3, 1))));
        assertEquals(List.of(LocalDate.of(2025, 3, 31)), candidates(conjunction, Order.FROM_LATEST_TO_EARLIEST, Range.atLeast(LocalDate.of(2025, 3, 30))));
        assertEquals(List.of(), candidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, Range.empty()));
    }

    @Test
    public void testAgainstNaiveDateCandidateStreamer() {
        // Includes invalid column values, short months, and century years with and without a leap day.
        final Conjunction<LocalDate> conjunction = Conjunction.of(
                EitherYear.of(1900, 1999, 2000, 2100),
                EitherMonth.of(0, 1, 2, 4, 12, 13),
                EitherDayOfMonth.of(-1, 0, 1, 28, 29, 30, 31, 32));
        for (final Order order : List.of(Order.FROM_EARLIEST_TO_LATEST, Order.FROM_LATEST_TO_EARLIEST)) {
            assertEquals(
                    conjunction.streamBy(NaiveDateCandidateStreamer.of(), order).collect(Collectors.toList()),
                    candidates(conjunction, order, conjunction.range()));
        }
    }

    @Test
    public void testOtherAtomsAreLeftToFiltering() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(
                EitherYear.of(2024), EitherMonth.of(2), EitherDayOfMonth.of(28, 29), EitherDayOfWeek.of(DayOfWeek.THURSDAY));
        final LocalDate leapDay = LocalDate.of(2024, 2, 29);
        assertEquals(List.of(LocalDate.of(2024, 2, 28), leapDay), candidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, conjunction.range()));
        assertEquals(
                List.of(leapDay),
                conjunction.streamBy(YearMonthDayCandidateStreamer.of(), Order.FROM_EARLIEST_TO_LATEST).collect(Collectors.toList()));
    }

    @Test
    public void testLocalDateBounds() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(
                EitherYear.of(Year.MIN_VALUE, Year.MAX_VALUE), EitherMonth.of(1, 12), EitherDayOfMonth.of(1, 31));
        final YearMonthDayCandidateStreamer candidateStreamer = YearMonthDayCandidateStreamer.of();
        assertEquals(List.of(LocalDate.MIN), candidates(conjunction, Order.FROM_LATEST_TO_EARLIEST, Range.atMost(LocalDate.MIN)));
        assertEquals(List.of(LocalDate.MAX), candidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, Range.atLeast(LocalDate.MAX)));
        assertEquals(LocalDate.MIN, conjunction.streamBy(candidateStreamer, Order.FROM_EARLIEST_TO_LATEST).findFirst().orElseThrow());
        assertEquals(LocalDate.MAX, conjunction.streamBy(candidateStreamer, Order.FROM_LATEST_TO_EARLIEST).findFirst().orElseThrow());
        assertTrue(conjunction.streamBy(candidateStreamer, Order.FROM_EARLIEST_TO_LATEST).spliterator().hasCharacteristics(Spliterator.SORTED));
        assertFalse(conjunction.streamBy(candidateStreamer, Order.FROM_LATEST_TO_EARLIEST).spliterator().hasCharacteristics(Spliterator.SORTED));
    }

    @Test
    public void testApplicable() {
        final YearMonthDayCandidateStreamer candidateStreamer = YearMonthDayCandidateStreamer.of();
        final EitherYear year = EitherYear.of(2024);
        final EitherMonth month = EitherMonth.of(2);
        final EitherDayOfMonth day = EitherDayOfMonth.of(29);
        for (final Order order : List.of(Order.FROM_EARLIEST_TO_LATEST, Order.FROM_LATEST_TO_EARLIEST)) {
            assertTrue(candidateStreamer.isApplicableTo(Conjunction.of(day, year, month), order));
            for (final Conjunction<LocalDate> incomplete : List.of(
                    Conjunction.of(month, day), Conjunction.of(year, day), Conjunction.of(year, month))) {
                assertFalse(candidateStreamer.isApplicableTo(incomplete, order));
                assertThrows(IllegalArgumentException.class, () -> candidateStreamer.streamCandidates(incomplete, order, Range.whole()));
                assertThrows(IllegalArgumentException.class, () -> candidateStreamer.streamCandidates(incomplete, order, Range.empty()));
            }
        }
    }

    @Test
    public void testNull() {
        final YearMonthDayCandidateStreamer candidateStreamer = YearMonthDayCandidateStreamer.of();
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherYear.of(2024), EitherMonth.of(2), EitherDayOfMonth.of(29));
        final Range<LocalDate> range = conjunction.range();
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(null, Order.FROM_EARLIEST_TO_LATEST, range));
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(conjunction, null, range));
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, null));
        assertThrows(NullPointerException.class, () -> candidateStreamer.isApplicableTo(null, Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(NullPointerException.class, () -> candidateStreamer.isApplicableTo(conjunction, null));
    }

    private static List<LocalDate> candidates(final Conjunction<LocalDate> conjunction, final Order order, final Range<LocalDate> range) {
        return YearMonthDayCandidateStreamer.of().streamCandidates(conjunction, order, range).collect(Collectors.toList());
    }
}
