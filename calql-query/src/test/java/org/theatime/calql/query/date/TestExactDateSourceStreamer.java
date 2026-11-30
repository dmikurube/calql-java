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

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;

public class TestExactDateSourceStreamer {
    @Test
    public void testIntersection() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(
                EitherDate.of(JAN1, JAN2, JAN3),
                EitherDate.of(JAN2, JAN3, JAN4));
        assertEquals(List.of(JAN2, JAN3), source(conjunction, Order.FROM_EARLIEST_TO_LATEST));
    }

    @Test
    public void testIntersectionBecomingEmpty() {
        // The intersection becomes empty at the second EitherDate. It must stay empty at the third EitherDate.
        final Conjunction<LocalDate> conjunction = Conjunction.of(
                EitherDate.of(JAN1, JAN3),
                EitherDate.of(JAN2),
                EitherDate.of(JAN2));
        assertEquals(List.of(), source(conjunction, Order.FROM_EARLIEST_TO_LATEST));
    }

    @Test
    public void testFromEarliestToLatest() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherDate.of(JAN3, JAN1, JAN2));
        assertEquals(List.of(JAN1, JAN2, JAN3), source(conjunction, Order.FROM_EARLIEST_TO_LATEST));
    }

    @Test
    public void testFromLatestToEarliest() {
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherDate.of(JAN3, JAN1, JAN2));
        assertEquals(List.of(JAN3, JAN2, JAN1), source(conjunction, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testApplicable() {
        final ExactDateSourceStreamer streamer = ExactDateSourceStreamer.of();
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherMonth.of(1), EitherDate.of(JAN1));
        assertTrue(streamer.isApplicableTo(conjunction, Order.FROM_EARLIEST_TO_LATEST));
        assertTrue(streamer.isApplicableTo(conjunction, Order.FROM_LATEST_TO_EARLIEST));
        assertEquals(List.of(JAN1), source(conjunction, Order.FROM_EARLIEST_TO_LATEST));
        assertEquals(List.of(JAN1), source(conjunction, Order.FROM_LATEST_TO_EARLIEST));
    }

    @Test
    public void testNotApplicable() {
        assertNotApplicable(Conjunction.of());
        assertNotApplicable(Conjunction.of(EitherYear.of(1970), EitherMonth.of(1)));
        assertNotApplicable(Conjunction.of(EitherYear.of(1970), NeitherDate.of(JAN1)));

        // It is not applicable without EitherDate even if the range is empty.
        assertNotApplicable(Conjunction.of(EitherYear.of(1970), EitherYear.of(1971)));
    }

    @Test
    public void testNull() {
        final ExactDateSourceStreamer streamer = ExactDateSourceStreamer.of();
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherDate.of(JAN1));
        assertThrows(NullPointerException.class, () -> streamer.sourceStreamFrom(null, Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(NullPointerException.class, () -> streamer.sourceStreamFrom(conjunction, null));
        assertThrows(NullPointerException.class, () -> streamer.isApplicableTo(null, Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(NullPointerException.class, () -> streamer.isApplicableTo(conjunction, null));
    }

    private static void assertNotApplicable(final Conjunction<LocalDate> conjunction) {
        for (final Order order : List.of(Order.FROM_EARLIEST_TO_LATEST, Order.FROM_LATEST_TO_EARLIEST)) {
            assertFalse(ExactDateSourceStreamer.of().isApplicableTo(conjunction, order));
            assertThrows(IllegalArgumentException.class, () -> ExactDateSourceStreamer.of().sourceStreamFrom(conjunction, order));
        }
    }

    private static List<LocalDate> source(final Conjunction<LocalDate> conjunction, final Order order) {
        return ExactDateSourceStreamer.of().sourceStreamFrom(conjunction, order).collect(Collectors.toList());
    }

    private static final LocalDate JAN1 = LocalDate.of(1970, 1, 1);
    private static final LocalDate JAN2 = LocalDate.of(1970, 1, 2);
    private static final LocalDate JAN3 = LocalDate.of(1970, 1, 3);
    private static final LocalDate JAN4 = LocalDate.of(1970, 1, 4);
}
