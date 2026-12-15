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

package org.theatime.calql.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.Spliterator;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.theatime.calql.query.date.EitherMonth;
import org.theatime.calql.query.date.NaiveDateCandidateStreamer;

public class TestOrderedStreams {
    @Test
    public void testFromEarliestToLatest() {
        assertEquals(
                List.of(1, 2, 3, 4, 5, 6, 7),
                ascending(Stream.of(2, 3, 7), Stream.of(1, 5), Stream.of(4, 6)));
    }

    @Test
    public void testFromLatestToEarliest() {
        assertEquals(
                List.of(7, 6, 5, 4, 3, 2, 1),
                descending(Stream.of(7, 3, 2), Stream.of(5, 1), Stream.of(6, 4)));
    }

    @Test
    public void testDuplicates() {
        assertEquals(List.of(1, 2, 3, 4), ascending(Stream.of(1, 2, 3), Stream.of(2, 3, 4), Stream.of(2, 4)));
        assertEquals(List.of(4, 3, 2, 1), descending(Stream.of(3, 2, 1), Stream.of(4, 3, 2), Stream.of(4, 2)));
        assertEquals(List.of(1, 2), ascending(Stream.of(1, 2), Stream.of(1, 2)));
    }

    @Test
    public void testNoStreams() {
        assertEquals(List.of(), ascending());
        assertEquals(List.of(), descending());
    }

    @Test
    public void testEmptyStreams() {
        assertEquals(List.of(), ascending(Stream.empty(), Stream.empty()));
        assertEquals(List.of(1, 2), ascending(Stream.empty(), Stream.of(1, 2), Stream.empty()));
        assertEquals(List.of(2, 1), descending(Stream.empty(), Stream.of(2, 1), Stream.empty()));
    }

    @Test
    public void testSingleStream() {
        assertEquals(List.of(1, 2, 3), ascending(Stream.of(1, 2, 3)));
        assertEquals(List.of(3, 2, 1), descending(Stream.of(3, 2, 1)));
    }

    @Test
    public void testRandomly() {
        final Random random = new Random(0L);
        for (int i = 0; i < 1000; i++) {
            final TreeSet<Integer> all = new TreeSet<>();
            final ArrayList<TreeSet<Integer>> sets = new ArrayList<>();
            final int numberOfSets = random.nextInt(6);
            for (int j = 0; j < numberOfSets; j++) {
                final TreeSet<Integer> set = new TreeSet<>();
                final int size = random.nextInt(20);
                for (int k = 0; k < size; k++) {
                    set.add(random.nextInt(50));
                }
                sets.add(set);
                all.addAll(set);
            }

            assertEquals(
                    new ArrayList<>(all),
                    OrderedStreams.merge(
                            sets.stream().map(TreeSet::stream).collect(Collectors.toList()),
                            Order.FROM_EARLIEST_TO_LATEST).collect(Collectors.toList()));
            assertEquals(
                    new ArrayList<>(all.descendingSet()),
                    OrderedStreams.merge(
                            sets.stream().map(set -> set.descendingSet().stream()).collect(Collectors.toList()),
                            Order.FROM_LATEST_TO_EARLIEST).collect(Collectors.toList()));
        }
    }

    @Test
    public void testMergedStreamsCanBeMerged() {
        final Stream<Integer> inner = OrderedStreams.merge(List.of(Stream.of(1, 4), Stream.of(2, 4)), Order.FROM_EARLIEST_TO_LATEST);
        assertEquals(List.of(1, 2, 3, 4, 5), ascending(inner, Stream.of(3, 4, 5)));
    }

    @Test
    public void testInfiniteStreams() {
        assertEquals(
                List.of(0, 2, 3, 4, 6, 8, 9),
                OrderedStreams.merge(
                        List.of(Stream.iterate(0, i -> i + 2), Stream.iterate(0, i -> i + 3)),
                        Order.FROM_EARLIEST_TO_LATEST).limit(7).collect(Collectors.toList()));
        assertEquals(
                List.of(0, -2, -3, -4, -6, -8, -9),
                OrderedStreams.merge(
                        List.of(Stream.iterate(0, i -> i - 2), Stream.iterate(0, i -> i - 3)),
                        Order.FROM_LATEST_TO_EARLIEST).limit(7).collect(Collectors.toList()));
    }

    @Test
    public void testReadsOnlyAsRequested() {
        final ArrayList<Integer> read = new ArrayList<>();
        final Iterator<Integer> merged = OrderedStreams.merge(
                List.of(Stream.of(1, 4).peek(read::add), Stream.of(2, 3).peek(read::add)),
                Order.FROM_EARLIEST_TO_LATEST).iterator();
        assertEquals(List.of(), read);

        assertEquals(1, merged.next());
        assertEquals(List.of(1, 2), read);

        assertEquals(2, merged.next());
        assertEquals(List.of(1, 2, 4), read);

        assertEquals(3, merged.next());
        assertEquals(List.of(1, 2, 4, 3), read);

        assertEquals(4, merged.next());
        assertFalse(merged.hasNext());
        assertThrows(NoSuchElementException.class, () -> merged.next());
        assertEquals(List.of(1, 2, 4, 3), read);
    }

    @Test
    public void testUntilMax() {
        // It does not go beyond LocalDate.MAX unless it is requested.
        final LocalDate beforeMax = LocalDate.MAX.minusDays(1);
        assertEquals(
                List.of(beforeMax, LocalDate.MAX),
                OrderedStreams.merge(
                        List.of(datesFrom(beforeMax), datesFrom(LocalDate.MAX)),
                        Order.FROM_EARLIEST_TO_LATEST).limit(2).collect(Collectors.toList()));

        final Stream<LocalDate> beyond = OrderedStreams.merge(
                List.of(datesFrom(beforeMax), datesFrom(LocalDate.MAX)), Order.FROM_EARLIEST_TO_LATEST);
        assertThrows(DateTimeException.class, () -> beyond.collect(Collectors.toList()));
    }

    @Test
    public void testSorted() {
        final Spliterator<Integer> ascending =
                OrderedStreams.merge(List.of(Stream.of(1, 3), Stream.of(2)), Order.FROM_EARLIEST_TO_LATEST).spliterator();
        assertTrue(ascending.hasCharacteristics(Spliterator.SORTED));
        final Spliterator<Integer> descending =
                OrderedStreams.merge(List.of(Stream.of(3, 1), Stream.of(2)), Order.FROM_LATEST_TO_EARLIEST).spliterator();
        assertFalse(descending.hasCharacteristics(Spliterator.SORTED));

        // Stream#sorted() works on infinite streams from the earliest to the latest, as it does not buffer the values.
        assertEquals(
                List.of(0, 2, 3),
                OrderedStreams.merge(
                        List.of(Stream.iterate(0, i -> i + 2), Stream.iterate(0, i -> i + 3)),
                        Order.FROM_EARLIEST_TO_LATEST).sorted().limit(3).collect(Collectors.toList()));
        assertEquals(
                List.of(1, 2, 3),
                OrderedStreams.merge(
                        List.of(Stream.of(3, 1), Stream.of(2)),
                        Order.FROM_LATEST_TO_EARLIEST).sorted().collect(Collectors.toList()));
    }

    @Test
    public void testClose() {
        final ArrayList<String> closed = new ArrayList<>();
        final Stream<Integer> merged = OrderedStreams.merge(
                List.of(Stream.of(1).onClose(() -> closed.add("s1")), Stream.of(2).onClose(() -> closed.add("s2"))),
                Order.FROM_EARLIEST_TO_LATEST);
        assertEquals(List.of(1, 2), merged.collect(Collectors.toList()));
        assertEquals(List.of(), closed);
        merged.close();
        assertEquals(List.of("s1", "s2"), closed);
    }

    @Test
    public void testCloseAllEvenIfSomeFail() {
        final ArrayList<String> closed = new ArrayList<>();
        final IllegalStateException failure = new IllegalStateException("s1");
        final Stream<Integer> merged = OrderedStreams.merge(
                List.of(
                        Stream.of(1).onClose(() -> {
                            throw failure;
                        }),
                        Stream.of(2).onClose(() -> closed.add("s2"))),
                Order.FROM_EARLIEST_TO_LATEST);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> merged.close()));
        assertEquals(List.of("s2"), closed);
    }

    @Test
    public void testNulls() {
        assertThrows(NullPointerException.class, () -> OrderedStreams.<Integer>merge(null, Order.FROM_EARLIEST_TO_LATEST));
        assertThrows(NullPointerException.class, () -> OrderedStreams.merge(List.of(Stream.of(1)), null));
        assertThrows(
                NullPointerException.class,
                () -> OrderedStreams.merge(Arrays.asList(Stream.of(1), null), Order.FROM_EARLIEST_TO_LATEST));
    }

    @SafeVarargs
    private static List<Integer> ascending(final Stream<Integer>... streams) {
        return OrderedStreams.merge(Arrays.asList(streams), Order.FROM_EARLIEST_TO_LATEST).collect(Collectors.toList());
    }

    @SafeVarargs
    private static List<Integer> descending(final Stream<Integer>... streams) {
        return OrderedStreams.merge(Arrays.asList(streams), Order.FROM_LATEST_TO_EARLIEST).collect(Collectors.toList());
    }

    private static Stream<LocalDate> datesFrom(final LocalDate date) {
        return NaiveDateCandidateStreamer.of().streamCandidates(
                Conjunction.of(EitherMonth.of(12)), Order.FROM_EARLIEST_TO_LATEST, Range.atLeast(date));
    }
}
