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

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.Iterator;
import java.util.NavigableSet;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.theatime.calql.query.Atom;
import org.theatime.calql.query.CandidateStreamer;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

/**
 * Streams dates specified by {@link EitherYear}, {@link EitherMonth}, and {@link EitherDayOfMonth} together.
 *
 * <p>For example, {@code year IN (2023, 2024) AND month = 2 AND day_of_month IN (28, 29)} yields
 * 2023-02-28, 2024-02-28, and 2024-02-29 in ascending order. It skips 2023-02-29 as it does not exist.
 *
 * <p>All three kinds of atoms must be present in the conjunction. For each column, only values common to
 * all such atoms are used. Other atoms, such as {@link EitherDayOfWeek}, are left to the caller to filter.
 */
public final class YearMonthDayCandidateStreamer implements CandidateStreamer<LocalDate> {
    private YearMonthDayCandidateStreamer() {
    }

    /**
     * Returns a new {@link YearMonthDayCandidateStreamer} that combines the given years, months, and days of the month as dates are requested.
     *
     * @return a new {@link YearMonthDayCandidateStreamer}
     */
    public static YearMonthDayCandidateStreamer of() {
        return new YearMonthDayCandidateStreamer();
    }

    @Override
    public boolean isApplicableTo(final Conjunction<LocalDate> conjunction, final Order order) {
        Objects.requireNonNull(conjunction, "conjunction");
        Objects.requireNonNull(order, "order");

        boolean hasYear = false;
        boolean hasMonth = false;
        boolean hasDay = false;
        for (final Atom<LocalDate> atom : conjunction) {
            if (atom instanceof EitherYear) {
                hasYear = true;
            } else if (atom instanceof EitherMonth) {
                hasMonth = true;
            } else if (atom instanceof EitherDayOfMonth) {
                hasDay = true;
            }
            if (hasYear && hasMonth && hasDay) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Stream<LocalDate> streamCandidates(
            final Conjunction<LocalDate> conjunction,
            final Order order,
            final Range<LocalDate> range) {
        Objects.requireNonNull(conjunction, "conjunction");
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(range, "range");

        // null means that the column has not been specified. An empty intersection must stay empty.
        TreeSet<Integer> years = null;
        TreeSet<Integer> months = null;
        TreeSet<Integer> days = null;
        for (final Atom<LocalDate> atom : conjunction) {
            if (atom instanceof EitherYear) {
                years = intersect(years, ((EitherYear) atom).years());
            } else if (atom instanceof EitherMonth) {
                months = intersect(months, ((EitherMonth) atom).months());
            } else if (atom instanceof EitherDayOfMonth) {
                days = intersect(days, ((EitherDayOfMonth) atom).daysOfMonth());
            }
        }
        if (years == null || months == null || days == null) {
            throw new IllegalArgumentException("conjunction requires EitherYear, EitherMonth, and EitherDayOfMonth: " + conjunction);
        }
        if (range.isEmpty()) {
            return Stream.empty();
        }

        final NavigableSet<Integer> selectedYears = years.subSet(
                range.lower().orElse(LocalDate.MIN).getYear(), true, range.upper().orElse(LocalDate.MAX).getYear(), true);
        final NavigableSet<Integer> selectedMonths = months.subSet(1, true, 12, true);
        final NavigableSet<Integer> selectedDays = days.subSet(1, true, 31, true);
        if (selectedYears.isEmpty() || selectedMonths.isEmpty() || selectedDays.isEmpty()) {
            return Stream.empty();
        }

        final Iterator<LocalDate> dates;
        int characteristics = Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.NONNULL | Spliterator.IMMUTABLE;
        if (order == Order.FROM_EARLIEST_TO_LATEST) {
            dates = new DateIterator(selectedYears, selectedMonths, selectedDays);
            characteristics |= Spliterator.SORTED;
        } else if (order == Order.FROM_LATEST_TO_EARLIEST) {
            dates = new DateIterator(selectedYears.descendingSet(), selectedMonths.descendingSet(), selectedDays.descendingSet());
        } else {
            throw new IllegalArgumentException("invalid date order: " + order);
        }

        // The first and last years may be only partially in the range.
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(dates, characteristics), false)
                .filter(range::contains);
    }

    private static TreeSet<Integer> intersect(final TreeSet<Integer> current, final Set<Integer> values) {
        if (current == null) {
            return new TreeSet<>(values);
        }
        current.retainAll(values);
        return current;
    }

    // Iterates the three sets in the same order, without building their Cartesian product.
    private static final class DateIterator implements Iterator<LocalDate> {
        DateIterator(final Set<Integer> years, final Set<Integer> months, final Set<Integer> days) {
            this.remainingYears = years.iterator();
            this.months = months;
            this.days = days;
        }

        @Override
        public boolean hasNext() {
            while (this.next == null) {
                if (this.remainingDays.hasNext()) {
                    final int day = this.remainingDays.next();
                    if (this.yearMonth.isValidDay(day)) {
                        this.next = this.yearMonth.atDay(day);
                    }
                } else if (this.remainingMonths.hasNext()) {
                    this.yearMonth = YearMonth.of(this.year, this.remainingMonths.next());
                    this.remainingDays = this.days.iterator();
                } else if (this.remainingYears.hasNext()) {
                    this.year = this.remainingYears.next();
                    this.remainingMonths = this.months.iterator();
                } else {
                    return false;
                }
            }
            return true;
        }

        @Override
        public LocalDate next() {
            if (!this.hasNext()) {
                throw new NoSuchElementException();
            }
            final LocalDate date = this.next;
            this.next = null;
            return date;
        }

        private final Iterator<Integer> remainingYears;
        private final Set<Integer> months;
        private final Set<Integer> days;

        private Iterator<Integer> remainingMonths = Collections.emptyIterator();
        private Iterator<Integer> remainingDays = Collections.emptyIterator();
        private int year;
        private YearMonth yearMonth;
        private LocalDate next;
    }
}
