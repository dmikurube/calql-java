/*
 * Copyright 2023-2026 Dai MIKURUBE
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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

public class TestDefaultDateCandidateStreamer {
    @Test
    public void testSimple() {
        final Stream<LocalDate> stream = Conjunction.of(AfterYear.orEqualTo(1970))
                .streamBy(DefaultDateCandidateStreamer.of(), Order.FROM_EARLIEST_TO_LATEST);

        final ArrayList<LocalDate> expected = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            expected.add(LocalDate.of(1970, 1, 1).plusDays(i));
        }
        assertDateStream(expected, stream);
    }

    @Test
    public void testEveryTenth() {
        final Stream<LocalDate> stream = Conjunction.of(AfterYear.orEqualTo(1970), EitherDayOfMonth.of(10))
                .streamBy(DefaultDateCandidateStreamer.of(), Order.FROM_EARLIEST_TO_LATEST);

        final ArrayList<LocalDate> expected = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            expected.add(LocalDate.of(1970, 1, 10).plusMonths(i));
        }
        assertDateStream(expected, stream);
    }

    @Test
    public void testExactDates() {
        final Stream<LocalDate> stream = Conjunction.of(EitherDate.of(
                    LocalDate.of(1972, 2, 27),
                    LocalDate.of(1973, 1, 18),
                    LocalDate.of(1974, 10, 8)))
                .streamBy(DefaultDateCandidateStreamer.of(), Order.FROM_EARLIEST_TO_LATEST);

        final ArrayList<LocalDate> expected = new ArrayList<>();
        expected.add(LocalDate.of(1972, 2, 27));
        expected.add(LocalDate.of(1973, 1, 18));
        expected.add(LocalDate.of(1974, 10, 8));
        assertDateStream(expected, stream);
    }

    @Test
    public void testExactDatesFromLatestToEarliest() {
        final Stream<LocalDate> stream = Conjunction.of(EitherDate.of(
                    LocalDate.of(1972, 2, 27),
                    LocalDate.of(1973, 1, 18),
                    LocalDate.of(1974, 10, 8)))
                .streamBy(DefaultDateCandidateStreamer.of(), Order.FROM_LATEST_TO_EARLIEST);

        final ArrayList<LocalDate> expected = new ArrayList<>();
        expected.add(LocalDate.of(1974, 10, 8));
        expected.add(LocalDate.of(1973, 1, 18));
        expected.add(LocalDate.of(1972, 2, 27));
        assertDateStream(expected, stream);
    }

    @Test
    public void testExceptDate() {
        final Stream<LocalDate> stream = Conjunction.of(AfterYear.orEqualTo(1970), NeitherDate.of(1970, 1, 3))
                .streamBy(DefaultDateCandidateStreamer.of(), Order.FROM_EARLIEST_TO_LATEST);

        final ArrayList<LocalDate> expected = new ArrayList<>();
        expected.add(LocalDate.of(1970, 1, 1));
        expected.add(LocalDate.of(1970, 1, 2));
        expected.add(LocalDate.of(1970, 1, 4));
        expected.add(LocalDate.of(1970, 1, 5));
        assertDateStream(expected, stream);
    }

    @Test
    public void testExceptYear() {
        final Stream<LocalDate> stream = Conjunction.of(AfterYear.orEqualTo(1970), NeitherYear.of(1970), EitherDayOfMonth.of(1))
                .streamBy(DefaultDateCandidateStreamer.of(), Order.FROM_EARLIEST_TO_LATEST);

        final ArrayList<LocalDate> expected = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            expected.add(LocalDate.of(1971, 1, 1).plusMonths(i));
        }
        assertDateStream(expected, stream);
    }

    @Test
    public void testMultipleYears() {
        final Stream<LocalDate> stream = Conjunction.of(EitherYear.of(1970, 1972), EitherMonth.of(2), EitherDayOfMonth.of(29))
                .streamBy(DefaultDateCandidateStreamer.of(), Order.FROM_EARLIEST_TO_LATEST);

        final ArrayList<LocalDate> expected = new ArrayList<>();
        expected.add(LocalDate.of(1972, 2, 29));
        assertEquals(expected, stream.collect(Collectors.toList()));
    }

    @Test
    public void testYearMonthDayAndExactDate() {
        final DefaultDateCandidateStreamer candidateStreamer = DefaultDateCandidateStreamer.of();
        final Conjunction<LocalDate> conjunction = Conjunction.of(
                EitherYear.of(2023, 2024), EitherMonth.of(2), EitherDayOfMonth.of(28, 29));
        final LocalDate leapDay = LocalDate.of(2024, 2, 29);
        assertEquals(
                List.of(leapDay, LocalDate.of(2024, 2, 28), LocalDate.of(2023, 2, 28)),
                candidateStreamer.streamCandidates(conjunction, Order.FROM_LATEST_TO_EARLIEST, conjunction.range())
                        .collect(Collectors.toList()));

        // EitherDate takes precedence even when the other three columns are all specified.
        final Conjunction<LocalDate> withDates = conjunction.with(EitherDate.of(LocalDate.of(2023, 2, 28), leapDay));
        assertEquals(
                List.of(LocalDate.of(2023, 2, 28), leapDay),
                candidateStreamer.streamCandidates(withDates, Order.FROM_EARLIEST_TO_LATEST, withDates.range())
                        .collect(Collectors.toList()));
    }

    @Test
    public void testOnlyInTheGivenRange() {
        // The conjunctions are unbounded, or wider than the given range.
        final Range<LocalDate> range = Range.between(LocalDate.of(1972, 2, 28), LocalDate.of(1972, 3, 1));
        assertEquals(
                List.of(LocalDate.of(1972, 2, 28), LocalDate.of(1972, 2, 29), LocalDate.of(1972, 3, 1)),
                DefaultDateCandidateStreamer.of()
                        .streamCandidates(Conjunction.of(EitherMonth.of(2)), Order.FROM_EARLIEST_TO_LATEST, range)
                        .collect(Collectors.toList()));
        assertEquals(
                List.of(LocalDate.of(1972, 2, 29)),
                DefaultDateCandidateStreamer.of()
                        .streamCandidates(
                                Conjunction.of(EitherDate.of(LocalDate.of(1972, 2, 27), LocalDate.of(1972, 2, 29), LocalDate.of(1973, 1, 18))),
                                Order.FROM_EARLIEST_TO_LATEST,
                                range)
                        .collect(Collectors.toList()));
    }

    @Test
    public void testEmptyRange() {
        for (final Conjunction<LocalDate> conjunction : List.of(Conjunction.of(EitherMonth.of(2)), Conjunction.of(EitherDate.of(1972, 2, 29)))) {
            assertEquals(
                    List.of(),
                    DefaultDateCandidateStreamer.of()
                            .streamCandidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, Range.empty())
                            .collect(Collectors.toList()));
        }
    }

    @Test
    public void testNull() {
        final DefaultDateCandidateStreamer candidateStreamer = DefaultDateCandidateStreamer.of();
        final Conjunction<LocalDate> conjunction = Conjunction.of(EitherYear.of(1970));
        final Range<LocalDate> range = conjunction.range();
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(null, Order.FROM_EARLIEST_TO_LATEST, range));
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(conjunction, null, range));
        assertThrows(NullPointerException.class, () -> candidateStreamer.streamCandidates(conjunction, Order.FROM_EARLIEST_TO_LATEST, null));
        assertThrows(NullPointerException.class, () -> candidateStreamer.isApplicableTo(null, Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(NullPointerException.class, () -> candidateStreamer.isApplicableTo(conjunction, null));
    }

    private static void assertDateStream(final List<LocalDate> expected, final Stream<LocalDate> actual) {
        assertEquals(expected, actual.limit(expected.size()).collect(Collectors.toList()));
    }
}
