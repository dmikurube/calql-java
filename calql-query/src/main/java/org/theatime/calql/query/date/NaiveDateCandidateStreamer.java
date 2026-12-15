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
import org.theatime.calql.query.CandidateStreamer;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

/**
 * Generates a naive stream of all dates.
 *
 * <p>If the range is unbounded in the direction of the order, the stream continues to {@link LocalDate#MAX} or
 * {@link LocalDate#MIN}, and fails with {@link java.time.DateTimeException} when going beyond that date.
 */
public final class NaiveDateCandidateStreamer implements CandidateStreamer<LocalDate> {
    private NaiveDateCandidateStreamer() {
    }

    /**
     * Returns a new {@link NaiveDateCandidateStreamer}, which streams all the dates in the given range, one by one.
     *
     * @return a new {@link NaiveDateCandidateStreamer}
     */
    public static NaiveDateCandidateStreamer of() {
        return new NaiveDateCandidateStreamer();
    }

    @Override
    public Stream<LocalDate> streamCandidates(
            final Conjunction<LocalDate> conjunction,
            final Order order,
            final Range<LocalDate> range) {
        Objects.requireNonNull(conjunction, "conjunction");
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(range, "range");

        if (range.isEmpty()) {
            return Stream.<LocalDate>empty();
        }

        final Optional<LocalDate> lower = range.lower();
        final Optional<LocalDate> upper = range.upper();

        // Spliterator.SORTED is set only in the "natural" order from the earliest to the latest.
        // Spliterator.SORTED is NOT set in the order from the latest to the earliest.
        //
        // Background:
        // java.util.stream.Stream makes use of SORTED only in the "natural" order, from the earliest to the latest in this case.
        //
        // From the earliest to the latest, SORTED lets Stream#sorted() pass the dates through without buffering them,
        // so that Stream#sorted() works with Stream#limit() even if the range is unbounded at the upper end.
        // SORTED is kept through Stream#filter(), which Conjunction#streamBy() calls.
        //
        // From the latest to the earliest, SORTED could be set with Spliterator#getComparator() for the reverse order,
        // but Stream does not make use of such SORTED. Even Stream#sorted(Comparator) with the same Comparator
        // sorts the dates again. It is not worth having a dedicated Spliterator only to set SORTED.
        //
        // Note that SORTED without a Comparator, as in Spliterators.spliteratorUnknownSize(), means the "natural" order.
        // If SORTED were set that way for the dates in the order from the latest to the earliest,
        // Stream would assume that the dates are already sorted from the earliest to the latest.
        // Stream#sorted() would then do nothing, and silently leave the dates in the order from the latest to the earliest.
        if (order == Order.FROM_EARLIEST_TO_LATEST) {
            if (!lower.isPresent()) {
                throw new IllegalArgumentException("range is unbounded at the lower end: " + range);
            }
            return StreamSupport.stream(Spliterators.spliteratorUnknownSize(
                         new NaiveDateIterator(lower.get(), upper, order),
                         Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.NONNULL | Spliterator.IMMUTABLE | Spliterator.SORTED),
                     false);
        } else if (order == Order.FROM_LATEST_TO_EARLIEST) {
            if (!upper.isPresent()) {
                throw new IllegalArgumentException("range is unbounded at the upper end: " + range);
            }
            return StreamSupport.stream(Spliterators.spliteratorUnknownSize(
                         new NaiveDateIterator(upper.get(), lower, order),
                         Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.NONNULL | Spliterator.IMMUTABLE),
                     false);
        } else {
            throw new IllegalArgumentException("invalid date order: " + order);
        }
    }

    @Override
    public boolean isApplicableTo(
            final Conjunction<LocalDate> conjunction,
            final Order order) {
        Objects.requireNonNull(conjunction, "conjunction");
        Objects.requireNonNull(order, "order");

        return true;
    }

    private static class NaiveDateIterator implements Iterator<LocalDate> {
        NaiveDateIterator(
                final LocalDate from,
                final Optional<LocalDate> to,
                final Order order) {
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

        private final LocalDate from;
        private final Optional<LocalDate> to;

        private final Order order;

        // The date returned last, or null until the first date is returned.
        private LocalDate last;
    }
}
