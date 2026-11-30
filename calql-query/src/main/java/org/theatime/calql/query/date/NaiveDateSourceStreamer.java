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

import java.time.LocalDate;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;
import org.theatime.calql.query.SourceStreamer;

/**
 * Generates a naive stream of all dates.
 */
public final class NaiveDateSourceStreamer implements SourceStreamer<LocalDate> {
    private NaiveDateSourceStreamer() {
    }

    /**
     * Returns a new streamer, which streams all the dates in the range of a conjunction, one by one.
     *
     * @return a new streamer
     */
    public static NaiveDateSourceStreamer of() {
        return new NaiveDateSourceStreamer();
    }

    @Override
    public Stream<LocalDate> sourceStreamFrom(
            final Conjunction<LocalDate> conjunction,
            final Order order) {
        Objects.requireNonNull(conjunction, "conjunction is null.");

        final Range<LocalDate> range = conjunction.range();
        if (range.isEmpty()) {
            return Stream.<LocalDate>empty();
        }

        final Optional<LocalDate> lower = range.lower();
        final Optional<LocalDate> upper = range.upper();

        if (order == Order.FROM_EARLIEST_TO_LATEST) {
            if (!lower.isPresent()) {
                throw new IllegalArgumentException("the range of conjunction is unbounded at the lower end: " + range);
            }
            return StreamSupport.stream(Spliterators.spliteratorUnknownSize(
                         new NaiveDateIterator(conjunction, lower.get(), upper, order),
                         Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.SORTED | Spliterator.NONNULL | Spliterator.IMMUTABLE),
                     false);
        } else if (order == Order.FROM_LATEST_TO_EARLIEST) {
            if (!upper.isPresent()) {
                throw new IllegalArgumentException("the range of conjunction is unbounded at the upper end: " + range);
            }
            return StreamSupport.stream(Spliterators.spliteratorUnknownSize(
                         new NaiveDateIterator(conjunction, upper.get(), lower, order),
                         Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.SORTED | Spliterator.NONNULL | Spliterator.IMMUTABLE),
                     false);
        } else {
            throw new IllegalArgumentException("invalid date order: " + order);
        }
    }

    @Override
    public boolean isApplicableTo(
            final Conjunction<LocalDate> conjunction,
            final Order order) {
        return true;
    }

    private static class NaiveDateIterator implements Iterator<LocalDate> {
        NaiveDateIterator(
                final Conjunction<LocalDate> conjunction,
                final LocalDate from,
                final Optional<LocalDate> to,
                final Order order) {
            this.conjunction = conjunction;
            this.from = from;
            this.to = to;
            this.order = order;

            this.last = null;
        }

        @Override
        public boolean hasNext() {
            // The first date always exists, as this iterator is not created for an empty range.
            if (this.last == null || !this.to.isPresent()) {
                return true;
            }

            if (this.order == Order.FROM_EARLIEST_TO_LATEST) {
                return this.last.isBefore(this.to.get());
            } else if (this.order == Order.FROM_LATEST_TO_EARLIEST) {
                return this.last.isAfter(this.to.get());
            } else {
                throw new IllegalArgumentException("invalid date order: " + this.order);
            }
        }

        @Override
        public LocalDate next() {
            if (!this.hasNext()) {
                throw new NoSuchElementException();
            }

            // The next date is calculated only when it is requested, not in advance when the last date is returned,
            // so that LocalDate.MAX and LocalDate.MIN are returned without going beyond them.
            if (this.last == null) {
                this.last = this.from;
            } else if (this.order == Order.FROM_EARLIEST_TO_LATEST) {
                this.last = this.last.plusDays(1);
            } else if (this.order == Order.FROM_LATEST_TO_EARLIEST) {
                this.last = this.last.minusDays(1);
            } else {
                throw new IllegalArgumentException("invalid date order: " + this.order);
            }

            return this.last;
        }

        private final Conjunction<LocalDate> conjunction;

        private final LocalDate from;
        private final Optional<LocalDate> to;

        private final Order order;

        // The date returned last, or null until the first date is returned.
        private LocalDate last;
    }
}
