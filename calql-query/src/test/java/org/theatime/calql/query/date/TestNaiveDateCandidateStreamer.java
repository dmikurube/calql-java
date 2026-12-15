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

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Spliterator;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

public class TestNaiveDateCandidateStreamer {
    @Test
    public void testFromEarliestToLatest() {
        assertEquals(
                List.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1)),
                datesIn(Range.between(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1)), Order.FROM_EARLIEST_TO_LATEST));
    }

    @Test
    public void testFromLatestToEarliest() {
        assertEquals(
                List.of(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 2, 28)),
                datesIn(Range.between(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1)), Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testSingleDate() {
        final Range<LocalDate> range = Range.between(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 2, 29));
        assertEquals(List.of(LocalDate.of(2024, 2, 29)), datesIn(range, Order.FROM_EARLIEST_TO_LATEST));
        assertEquals(List.of(LocalDate.of(2024, 2, 29)), datesIn(range, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testEmptyRange() {
        assertEquals(List.of(), datesIn(Range.empty(), Order.FROM_EARLIEST_TO_LATEST));
        assertEquals(List.of(), datesIn(Range.empty(), Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testOnlyTheGivenRange() {
        // It streams the dates in the given range, without looking at the conjunction.
        final Range<LocalDate> range = Range.between(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1));
        final List<LocalDate> expected = List.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1));
        for (final Conjunction<LocalDate> conjunction : List.of(
                Conjunction.of(EitherMonth.of(2)),
                Conjunction.of(EitherYear.of(2024)),
                Conjunction.of(EitherYear.of(1970)))) {
            assertEquals(
                    expected,
                    NaiveDateCandidateStreamer.of().streamCandidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, range).collect(Collectors.toList()));
        }
    }

    @Test
    public void testUntilMax() {
        final LocalDate beforeMax = LocalDate.MAX.minusDays(1);
        final Range<LocalDate> range = Range.between(beforeMax, LocalDate.MAX);
        assertEquals(List.of(beforeMax, LocalDate.MAX), datesIn(range, Order.FROM_EARLIEST_TO_LATEST));
        assertEquals(List.of(LocalDate.MAX, beforeMax), datesIn(range, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testUntilMin() {
        final LocalDate afterMin = LocalDate.MIN.plusDays(1);
        final Range<LocalDate> range = Range.between(LocalDate.MIN, afterMin);
        assertEquals(List.of(LocalDate.MIN, afterMin), datesIn(range, Order.FROM_EARLIEST_TO_LATEST));
        assertEquals(List.of(afterMin, LocalDate.MIN), datesIn(range, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testBeyondMax() {
        // The range has no upper end. It streams the dates until LocalDate.MAX, and fails when going beyond it.
        final LocalDate beforeMax = LocalDate.MAX.minusDays(1);
        final Range<LocalDate> range = Range.atLeast(beforeMax);
        assertEquals(
                List.of(beforeMax, LocalDate.MAX),
                NaiveDateCandidateStreamer.of().streamCandidates(Conjunction.of(), Order.FROM_EARLIEST_TO_LATEST, range).limit(2).collect(Collectors.toList()));
        assertThrows(DateTimeException.class, () -> datesIn(range, Order.FROM_EARLIEST_TO_LATEST));
    }

    @Test
    public void testBeyondMin() {
        // The range has no lower end. It streams the dates until LocalDate.MIN, and fails when going beyond it.
        final LocalDate afterMin = LocalDate.MIN.plusDays(1);
        final Range<LocalDate> range = Range.atMost(afterMin);
        assertEquals(
                List.of(afterMin, LocalDate.MIN),
                NaiveDateCandidateStreamer.of().streamCandidates(Conjunction.of(), Order.FROM_LATEST_TO_EARLIEST, range).limit(2).collect(Collectors.toList()));
        assertThrows(DateTimeException.class, () -> datesIn(range, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testSorted() {
        final Range<LocalDate> range = Range.between(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1));
        final List<LocalDate> expected = List.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1));
        for (final Order order : List.of(Order.FROM_EARLIEST_TO_LATEST, Order.FROM_LATEST_TO_EARLIEST)) {
            assertEquals(
                    expected,
                    NaiveDateCandidateStreamer.of().streamCandidates(Conjunction.of(), order, range).sorted().collect(Collectors.toList()));
        }
    }

    @Test
    public void testSortedCharacteristic() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherYear.of(2024));
        final NaiveDateCandidateStreamer candidateStreamer = NaiveDateCandidateStreamer.of();
        assertTrue(conjunction.streamBy(candidateStreamer, Order.FROM_EARLIEST_TO_LATEST).spliterator().hasCharacteristics(Spliterator.SORTED));
        assertFalse(conjunction.streamBy(candidateStreamer, Order.FROM_LATEST_TO_EARLIEST).spliterator().hasCharacteristics(Spliterator.SORTED));
    }

    @Test
    public void testUnboundedAtTheEndToStartFrom() {
        // It is applicable, but there is no date to start from.
        for (final Order order : List.of(Order.FROM_EARLIEST_TO_LATEST, Order.FROM_LATEST_TO_EARLIEST)) {
            assertTrue(NaiveDateCandidateStreamer.of().isApplicableTo(Conjunction.of(), order));
            assertThrows(IllegalArgumentException.class, () -> datesIn(Range.whole(), order));
        }
        assertThrows(IllegalArgumentException.class, () -> datesIn(Range.atMost(LocalDate.of(2024, 1, 1)), Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(IllegalArgumentException.class, () -> datesIn(Range.atLeast(LocalDate.of(2024, 1, 1)), Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testNull() {
        final NaiveDateCandidateStreamer candidateStreamer = NaiveDateCandidateStreamer.of();
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherYear.of(2024));
        final Range<LocalDate> range = conjunction.range();
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(null, Order.FROM_EARLIEST_TO_LATEST, range));
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(conjunction, null, range));
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, null));
        assertThrows(NullPointerException.class, () -> candidateStreamer.isApplicableTo(null, Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(NullPointerException.class, () -> candidateStreamer.isApplicableTo(conjunction, null));
    }

    private static List<LocalDate> datesIn(final Range<LocalDate> range, final Order order) {
        return NaiveDateCandidateStreamer.of().streamCandidates(Conjunction.of(), order, range).collect(Collectors.toList());
    }
}
