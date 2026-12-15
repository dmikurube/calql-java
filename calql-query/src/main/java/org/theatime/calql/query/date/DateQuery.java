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
import java.util.Objects;
import java.util.stream.Stream;
import org.theatime.calql.query.DefaultQueryOptimizer;
import org.theatime.calql.query.InvalidQueryException;
import org.theatime.calql.query.NegationNormalFormula;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

/**
 * A query of the dates that satisfy a formula, from {@link DateQueryEngine#where(org.theatime.calql.query.Formula)}.
 *
 * <p>{@link #stream()} requires both the order and the limit. There is no default order, and a query may match
 * infinitely many dates, such as {@code AfterYear.orEqualTo(2024)} from the earliest to the latest.
 *
 * <p>A query is immutable. {@link #orderBy(Order)} and {@link #limit(long)} return a new query, so that a query can be
 * the base of other queries in different orders or with different limits.
 */
public final class DateQuery {
    // Called by DateQueryEngine#where(), without the order and the limit.
    DateQuery(
            final DefaultQueryOptimizer<LocalDate> optimizer,
            final NegationNormalFormula<LocalDate> formula,
            final Range<LocalDate> range) {
        this(optimizer, formula, range, null, null);
    }

    private DateQuery(
            final DefaultQueryOptimizer<LocalDate> optimizer,
            final NegationNormalFormula<LocalDate> formula,
            final Range<LocalDate> range,
            final Order order,
            final Long limit) {
        this.optimizer = optimizer;
        this.formula = formula;
        this.range = range;
        this.order = order;
        this.limit = limit;
    }

    /**
     * Returns a new query in {@code order}, with the formula and the limit of this query.
     *
     * @param order  the order of the dates to stream, not null
     * @return a new query in {@code order}
     * @throws NullPointerException  if {@code order} is null
     */
    public DateQuery orderBy(final Order order) {
        Objects.requireNonNull(order, "order");
        return new DateQuery(this.optimizer, this.formula, this.range, order, this.limit);
    }

    /**
     * Returns a new query with the limit of {@code maxSize} dates, with the formula and the order of this query.
     *
     * @param maxSize  the number of dates to stream at most
     * @return a new query with the limit of {@code maxSize} dates
     * @throws IllegalArgumentException  if {@code maxSize} is negative
     */
    public DateQuery limit(final long maxSize) {
        if (maxSize < 0) {
            throw new IllegalArgumentException("maxSize is negative: " + maxSize);
        }
        return new DateQuery(this.optimizer, this.formula, this.range, this.order, maxSize);
    }

    /**
     * Streams the dates that satisfy the formula, in the order, up to the limit.
     *
     * <p>The query is checked when this method is called, not later when the dates are read from the stream.
     *
     * <p>The stream may not end, if fewer dates than the limit satisfy the formula, and the range of the dates to query
     * is unbounded at the end to finish at. For example, {@code year >= 2024 AND month = 2 AND day_of_month = 30}
     * from the earliest to the latest goes through all the dates from 2024-01-01. If the stream goes beyond
     * {@link LocalDate#MAX}, or {@link LocalDate#MIN} from the latest to the earliest,
     * {@link java.time.DateTimeException} is thrown when the dates are read.
     *
     * @return the dates that satisfy the formula, in the order, up to the limit
     * @throws IllegalStateException  if the order or the limit is not set
     * @throws InvalidQueryException  if the range of the dates to query has no date to start from in the order,
     *   such as {@code BeforeYear.of(2024)} from the earliest to the latest, without the lower end of the range of
     *   the engine
     * @throws IllegalArgumentException  if the {@link org.theatime.calql.query.CandidateStreamer} of the engine is not
     *   applicable to a conjunction of atoms in the formula
     */
    public Stream<LocalDate> stream() {
        if (this.order == null) {
            throw new IllegalStateException("order is not set by orderBy()");
        }
        if (this.limit == null) {
            throw new IllegalStateException("limit is not set by limit()");
        }

        // The empty range has no ends, but it needs no start, as nothing is streamed in it.
        if (!this.range.isEmpty()) {
            if (this.order == Order.FROM_EARLIEST_TO_LATEST && !this.range.lower().isPresent()) {
                throw new InvalidQueryException(
                        "query has no date to start from the earliest, as its range is unbounded at the lower end: "
                                + this.range);
            }
            if (this.order == Order.FROM_LATEST_TO_EARLIEST && !this.range.upper().isPresent()) {
                throw new InvalidQueryException(
                        "query has no date to start from the latest, as its range is unbounded at the upper end: "
                                + this.range);
            }
        }

        return this.optimizer.streamCandidates(this.formula, this.order, this.range)
                .filter(this.formula)
                .limit(this.limit);
    }

    private final DefaultQueryOptimizer<LocalDate> optimizer;

    private final NegationNormalFormula<LocalDate> formula;

    // The range of the engine, narrowed down by the range of the formula.
    private final Range<LocalDate> range;

    // null if not set by orderBy().
    private final Order order;

    // null if not set by limit().
    private final Long limit;
}
