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

public class TestNaiveDateSourceStreamer {
    @Test
    public void testFromEarliestToLatest() {
        assertEquals(
                List.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1)),
                datesOf(Conjunction.of(EitherDate.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1))), Order.FROM_EARLIEST_TO_LATEST));
    }

    @Test
    public void testFromLatestToEarliest() {
        assertEquals(
                List.of(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 2, 28)),
                datesOf(Conjunction.of(EitherDate.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1))), Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testSingleDate() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherDate.of(2024, 2, 29));
        assertEquals(List.of(LocalDate.of(2024, 2, 29)), datesOf(conjunction, Order.FROM_EARLIEST_TO_LATEST));
        assertEquals(List.of(LocalDate.of(2024, 2, 29)), datesOf(conjunction, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testUntilMax() {
        final LocalDate beforeMax = LocalDate.MAX.minusDays(1);
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherDate.of(beforeMax, LocalDate.MAX));
        assertEquals(List.of(beforeMax, LocalDate.MAX), datesOf(conjunction, Order.FROM_EARLIEST_TO_LATEST));
        assertEquals(List.of(LocalDate.MAX, beforeMax), datesOf(conjunction, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testUntilMin() {
        final LocalDate afterMin = LocalDate.MIN.plusDays(1);
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherDate.of(LocalDate.MIN, afterMin));
        assertEquals(List.of(LocalDate.MIN, afterMin), datesOf(conjunction, Order.FROM_EARLIEST_TO_LATEST));
        assertEquals(List.of(afterMin, LocalDate.MIN), datesOf(conjunction, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testBeyondMax() {
        // The range has no upper end. It streams the dates until LocalDate.MAX, and fails when going beyond it.
        final Conjunction<LocalDate> conjunction = Conjunction.of(AfterYear.orEqualTo(LocalDate.MAX.getYear()));
        final List<LocalDate> dates = NaiveDateSourceStreamer.of()
                .sourceStreamFrom(conjunction, Order.FROM_EARLIEST_TO_LATEST)
                .limit(LocalDate.MAX.lengthOfYear())
                .collect(Collectors.toList());
        assertEquals(LocalDate.MAX, dates.get(dates.size() - 1));
        assertThrows(DateTimeException.class, () -> datesOf(conjunction, Order.FROM_EARLIEST_TO_LATEST));
    }

    @Test
    public void testBeyondMin() {
        // The range has no lower end. It streams the dates until LocalDate.MIN, and fails when going beyond it.
        final Conjunction<LocalDate> conjunction = Conjunction.of(BeforeYear.orEqualTo(LocalDate.MIN.getYear()));
        final List<LocalDate> dates = NaiveDateSourceStreamer.of()
                .sourceStreamFrom(conjunction, Order.FROM_LATEST_TO_EARLIEST)
                .limit(LocalDate.MIN.lengthOfYear())
                .collect(Collectors.toList());
        assertEquals(LocalDate.MIN, dates.get(dates.size() - 1));
        assertThrows(DateTimeException.class, () -> datesOf(conjunction, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testSorted() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherDate.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1)));
        final List<LocalDate> expected = List.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1));
        assertEquals(
                expected,
                NaiveDateSourceStreamer.of().sourceStreamFrom(conjunction, Order.FROM_EARLIEST_TO_LATEST).sorted().collect(Collectors.toList()));
        assertEquals(
                expected,
                NaiveDateSourceStreamer.of().sourceStreamFrom(conjunction, Order.FROM_LATEST_TO_EARLIEST).sorted().collect(Collectors.toList()));
    }

    @Test
    public void testSortedCharacteristic() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherYear.of(2024));
        final NaiveDateSourceStreamer streamer = NaiveDateSourceStreamer.of();
        assertTrue(conjunction.streamBy(streamer, Order.FROM_EARLIEST_TO_LATEST).spliterator().hasCharacteristics(Spliterator.SORTED));
        assertFalse(conjunction.streamBy(streamer, Order.FROM_LATEST_TO_EARLIEST).spliterator().hasCharacteristics(Spliterator.SORTED));
    }

    @Test
    public void testUnboundedAtTheEndToStartFrom() {
        // It is applicable, but there is no date to start from.
        final NaiveDateSourceStreamer streamer = NaiveDateSourceStreamer.of();
        for (final Order order : List.of(Order.FROM_EARLIEST_TO_LATEST, Order.FROM_LATEST_TO_EARLIEST)) {
            assertTrue(streamer.isApplicableTo(Conjunction.of(EitherMonth.of(2)), order));
            assertThrows(IllegalArgumentException.class, () -> streamer.sourceStreamFrom(Conjunction.of(EitherMonth.of(2)), order));
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> streamer.sourceStreamFrom(Conjunction.of(BeforeYear.of(2024)), Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(
                IllegalArgumentException.class,
                () -> streamer.sourceStreamFrom(Conjunction.of(AfterYear.of(2024)), Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testNull() {
        final NaiveDateSourceStreamer streamer = NaiveDateSourceStreamer.of();
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherYear.of(2024));
        assertThrows(NullPointerException.class, () -> streamer.sourceStreamFrom(null, Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(NullPointerException.class, () -> streamer.sourceStreamFrom(conjunction, null));
        assertThrows(NullPointerException.class, () -> streamer.isApplicableTo(null, Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(NullPointerException.class, () -> streamer.isApplicableTo(conjunction, null));
    }

    private static List<LocalDate> datesOf(final Conjunction<LocalDate> conjunction, final Order order) {
        return NaiveDateSourceStreamer.of().sourceStreamFrom(conjunction, order).collect(Collectors.toList());
    }
}
