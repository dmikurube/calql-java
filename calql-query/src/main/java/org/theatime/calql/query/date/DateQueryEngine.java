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

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Objects;
import org.theatime.calql.query.CandidateStreamer;
import org.theatime.calql.query.DefaultQueryOptimizer;
import org.theatime.calql.query.Formula;
import org.theatime.calql.query.InvalidQueryException;
import org.theatime.calql.query.NegationNormalFormula;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

/**
 * Queries the virtual table of dates for the dates that satisfy a formula.
 *
 * <p>For example, the following streams the last three February 29s in the 21st century.
 *
 * <pre>{@code
 * DateQueryEngine engine = DateQueryEngine.builder()
 *         .range(Range.between(LocalDate.of(2001, 1, 1), LocalDate.of(2100, 12, 31)))
 *         .build();
 * List<LocalDate> dates = engine.where(EitherMonth.of(2).and(EitherDayOfMonth.of(29)))
 *         .orderBy(Order.FROM_LATEST_TO_EARLIEST)
 *         .limit(3)
 *         .stream()
 *         .collect(Collectors.toList());  // [2096-02-29, 2092-02-29, 2088-02-29]
 * }</pre>
 *
 * <p>The table has the dates unbounded in both directions. An engine can have a range of the dates to query,
 * which is unbounded at both ends by default. A query to an engine streams only the dates in the range of the engine.
 *
 * <p>The engine uses {@link DefaultQueryOptimizer} with its {@link CandidateStreamer} to stream candidate dates.
 * It filters the candidates by the formula.
 *
 * <p>An engine is immutable. Build an engine by {@link Builder}, which is mutable.
 */
public final class DateQueryEngine {
    private DateQueryEngine(final Range<LocalDate> range, final DefaultQueryOptimizer<LocalDate> optimizer) {
        this.range = range;
        this.optimizer = optimizer;
    }

    /**
     * Returns a new builder of an engine, with the default settings.
     *
     * @return a new builder of an engine
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns a query of the dates that satisfy {@code formula}.
     *
     * <p>The order and the limit have to be set to the query by {@link DateQuery#orderBy(Order)} and
     * {@link DateQuery#limit(long)}, before {@link DateQuery#stream()}.
     *
     * <p>{@code formula} is invalid if a value in it makes a bound of a range that {@link LocalDate} cannot represent,
     * such as {@code EitherYear.of(1_000_000_000)}, or {@code AfterYear.of(999_999_999)} whose range would start from
     * the year 1000000000. A value that makes no bound, such as in {@code NeitherYear.of(1_000_000_000)}, is not
     * an error, as it only tests the dates.
     *
     * @param formula  the formula that the dates should satisfy, not null
     * @return a query of the dates that satisfy {@code formula}, without its order and its limit
     * @throws InvalidQueryException  if a value in {@code formula} makes a bound of a range that {@link LocalDate}
     *   cannot represent
     * @throws NullPointerException  if {@code formula} is null
     */
    public DateQuery where(final Formula<LocalDate> formula) {
        Objects.requireNonNull(formula, "formula");

        final NegationNormalFormula<LocalDate> negationNormalFormula = formula.toNegationNormalForm();
        final Range<LocalDate> formulaRange;
        try {
            formulaRange = negationNormalFormula.range();
        } catch (final DateTimeException ex) {
            throw new InvalidQueryException("formula has a value that makes a bound out of LocalDate: " + formula, ex);
        }
        return new DateQuery(this.optimizer, negationNormalFormula, this.range.intersection(formulaRange));
    }

    /**
     * A builder of {@link DateQueryEngine}.
     *
     * <p>A builder is mutable. Its methods change the builder itself, and return the builder itself.
     */
    public static final class Builder {
        private Builder() {
            this.range = Range.whole();
            this.candidateStreamer = DefaultDateCandidateStreamer.of();
        }

        /**
         * Sets the range of the dates to query.
         *
         * <p>A query to the engine streams only the dates in {@code range}. If a query has no date to start from in
         * its order by itself, such as {@code BeforeYear.of(2024)} from the earliest to the latest, it starts from
         * the end of {@code range}.
         *
         * <p>It is the whole range, unbounded at both ends, by default.
         *
         * @param range  the range of the dates to query, not null
         * @return this builder
         * @throws NullPointerException  if {@code range} is null
         */
        public Builder range(final Range<LocalDate> range) {
            this.range = Objects.requireNonNull(range, "range");
            return this;
        }

        /**
         * Sets the {@link CandidateStreamer} for each conjunction of atoms in the formula of a query.
         *
         * <p>{@code candidateStreamer} has to be applicable to any conjunction in any order, such as by falling back to
         * {@link NaiveDateCandidateStreamer}, as {@link DefaultDateCandidateStreamer} does. Otherwise,
         * {@link DateQuery#stream()} throws {@link IllegalArgumentException} for a query with a conjunction that
         * {@code candidateStreamer} is not applicable to.
         *
         * <p>It is {@link DefaultDateCandidateStreamer} by default.
         *
         * @param candidateStreamer  the {@link CandidateStreamer} for each conjunction, not null
         * @return this builder
         * @throws NullPointerException  if {@code candidateStreamer} is null
         */
        public Builder candidateStreamer(final CandidateStreamer<LocalDate> candidateStreamer) {
            this.candidateStreamer = Objects.requireNonNull(candidateStreamer, "candidateStreamer");
            return this;
        }

        /**
         * Builds a new engine with the settings of this builder.
         *
         * <p>Changing this builder afterwards does not change the engine.
         *
         * @return a new engine
         */
        public DateQueryEngine build() {
            return new DateQueryEngine(this.range, DefaultQueryOptimizer.of(this.candidateStreamer));
        }

        private Range<LocalDate> range;

        private CandidateStreamer<LocalDate> candidateStreamer;
    }

    private final Range<LocalDate> range;

    private final DefaultQueryOptimizer<LocalDate> optimizer;
}
