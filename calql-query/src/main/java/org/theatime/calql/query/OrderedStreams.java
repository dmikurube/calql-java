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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Operates on streams whose values are in {@link Order}.
 */
final class OrderedStreams {
    private OrderedStreams() {
        // No instantiation.
    }

    /**
     * Merges {@code streams} into one stream in {@code order}, without duplicates.
     *
     * <p>Each of {@code streams} must be in {@code order}, without duplicates. A value that is in two or more of
     * {@code streams} is streamed only once.
     *
     * <p>The values are read from {@code streams} only as they are requested from the merged stream, so that
     * {@code streams} can be infinite. Closing the merged stream closes all of {@code streams}.
     *
     * @param <T>  the type of values to stream
     * @param streams  the streams to merge, not null, and not containing null
     * @param order  the order of the values in {@code streams}, and in the merged stream, not null
     * @return the merged stream, which is empty if {@code streams} is empty
     * @throws NullPointerException  if {@code streams} or {@code order} is null, or {@code streams} contains null
     */
    static <T extends Comparable<? super T>> Stream<T> merge(final List<Stream<T>> streams, final Order order) {
        Objects.requireNonNull(streams, "streams");
        Objects.requireNonNull(order, "order");

        final Comparator<T> comparator;
        int characteristics = Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.NONNULL;
        if (order == Order.FROM_EARLIEST_TO_LATEST) {
            comparator = Comparator.<T>naturalOrder();
            // Spliterator.SORTED is set only in the "natural" order, as java.util.stream.Stream makes use of SORTED only
            // in the "natural" order. See the comment in NaiveDateCandidateStreamer for the details.
            characteristics |= Spliterator.SORTED;
        } else if (order == Order.FROM_LATEST_TO_EARLIEST) {
            comparator = Comparator.<T>reverseOrder();
        } else {
            throw new IllegalArgumentException("invalid order: " + order);
        }

        final ArrayList<Iterator<T>> iterators = new ArrayList<>();
        for (final Stream<T> stream : streams) {
            Objects.requireNonNull(stream, "stream");
            iterators.add(stream.iterator());
        }

        Stream<T> merged = StreamSupport.stream(
                Spliterators.spliteratorUnknownSize(new MergingIterator<T>(iterators, comparator), characteristics), false);
        // Stream runs all of its close handlers even if some of them throw exceptions, so that all the streams are closed.
        for (final Stream<T> stream : streams) {
            merged = merged.onClose(stream::close);
        }
        return merged;
    }

    private static final class MergingIterator<T> implements Iterator<T> {
        MergingIterator(final List<Iterator<T>> iterators, final Comparator<T> comparator) {
            this.comparator = comparator;
            this.peeked = new PriorityQueue<>((s1, s2) -> comparator.compare(s1.head, s2.head));
            this.toAdvance = new ArrayList<>();
            for (final Iterator<T> iterator : iterators) {
                this.toAdvance.add(new Source<T>(iterator));
            }
        }

        @Override
        public boolean hasNext() {
            for (final Source<T> source : this.toAdvance) {
                if (source.advance()) {
                    this.peeked.add(source);
                }
            }
            this.toAdvance.clear();
            return !this.peeked.isEmpty();
        }

        @Override
        public T next() {
            if (!this.hasNext()) {
                throw new NoSuchElementException();
            }

            final T next = this.peeked.peek().head;
            // Two or more sources can have the same value at their heads. All of them are to be advanced together,
            // so that the value is returned only once.
            while (!this.peeked.isEmpty() && this.comparator.compare(this.peeked.peek().head, next) == 0) {
                this.toAdvance.add(this.peeked.remove());
            }
            return next;
        }

        private final Comparator<T> comparator;

        // The sources whose heads have not been returned yet, from the source of the head to be returned next.
        private final PriorityQueue<Source<T>> peeked;

        // The sources whose heads have already been returned, or have not been read yet.
        //
        // They are advanced only when the next value is requested, not in advance when the last value is returned.
        // Reading a value that is not requested could take long, never end, or fail, such as by going beyond LocalDate.MAX.
        private final ArrayList<Source<T>> toAdvance;
    }

    private static final class Source<T> {
        Source(final Iterator<T> iterator) {
            this.iterator = iterator;
            this.head = null;
        }

        boolean advance() {
            if (!this.iterator.hasNext()) {
                return false;
            }
            this.head = this.iterator.next();
            return true;
        }

        private final Iterator<T> iterator;

        // The value read last from the iterator, or null until the first value is read.
        private T head;
    }
}
