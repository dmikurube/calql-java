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
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Streams the candidates of the values that may satisfy a formula in negation normal form, by combining the streams
 * from a {@link CandidateStreamer}.
 *
 * <p>It is an optimizer, as everything it does is for efficiency. Streaming all the values in the range would also be
 * correct, as the caller filters the candidates by the formula afterwards. Unlike an optimizer of relational databases,
 * which builds an execution plan to execute afterwards, it builds the stream of the candidates directly.
 *
 * <p>It walks the formula as written, without expanding it to disjunctive normal form. It splits the formula into
 * conjunctions of atoms, and streams the candidates for each conjunction from the given {@link CandidateStreamer}:
 *
 * <ul>
 * <li>An "or" merges the streams of its operands in order, without duplicates.
 * <li>An "and" streams the candidates for the conjunction of its atoms. Its other operands, such as "or"s, are left
 *   to filtering afterwards, but their ranges still narrow down the range to stream.
 * <li>An atom streams the candidates for the conjunction of only itself.
 * <li>Any other formula, such as of a user-defined class, streams the candidates for the empty conjunction,
 *   which are all the values in its range.
 * </ul>
 *
 * <p>Each operand is streamed only in the range narrowed down by the range of the operand.
 * For example, {@code (year = 2024 AND month = 2) OR date = 2030-01-01} streams the candidates only in 2024 and on
 * 2030-01-01, but not in the years from 2025 to 2029.
 *
 * <p>The given {@link CandidateStreamer} chooses how to stream candidates for each conjunction.
 * For example, {@link org.theatime.calql.query.date.DefaultDateCandidateStreamer} delegates to the first
 * applicable implementation.
 *
 * <p>{@link org.theatime.calql.query.date.DateQueryEngine} streams the candidates by this optimizer, with the
 * {@link CandidateStreamer} given to the engine.
 *
 * @param <T> the type of values to stream
 */
public final class DefaultQueryOptimizer<T extends Comparable<? super T>> {
    private DefaultQueryOptimizer(final CandidateStreamer<T> candidateStreamer) {
        this.candidateStreamer = candidateStreamer;
    }

    /**
     * Returns a new optimizer, which streams the candidates for each conjunction from {@code candidateStreamer}.
     *
     * @param <T>  the type of values to stream
     * @param candidateStreamer  the {@link CandidateStreamer} for each conjunction, not null
     * @return a new optimizer
     * @throws NullPointerException  if {@code candidateStreamer} is null
     */
    public static <T extends Comparable<? super T>> DefaultQueryOptimizer<T> of(final CandidateStreamer<T> candidateStreamer) {
        Objects.requireNonNull(candidateStreamer, "candidateStreamer");
        return new DefaultQueryOptimizer<T>(candidateStreamer);
    }

    /**
     * Streams the candidates of the values in {@code range} that may satisfy {@code formula}, in {@code order}.
     *
     * <p>The stream contains all the values in {@code range} that satisfy {@code formula}. The stream may also contain
     * values in {@code range} that do not satisfy {@code formula}, so the caller has to filter the stream by
     * {@code formula} afterwards. The values in the stream are in {@code order}, without duplicates.
     *
     * <p>This optimizer does not verify the streams from the given {@link CandidateStreamer}.
     * If an input stream misses a value or is out of {@code order}, the result may also miss a value
     * or be out of {@code order}.
     *
     * <p>The given {@link CandidateStreamer} is called for every conjunction, and {@link IllegalArgumentException} is
     * thrown, when this method is called, not later when the values are read from the stream.
     *
     * @param formula  the formula to stream the candidates for, not null
     * @param order  the order of the values to stream, not null
     * @param range  the range of the values to stream, not null
     * @return the candidates of the values in {@code range} that may satisfy {@code formula}, in {@code order}
     * @throws IllegalArgumentException  if {@code range}, narrowed down by the range of {@code formula},
     *   is unbounded at the end to start from in {@code order},
     *   or if the given {@link CandidateStreamer} is not applicable to a conjunction in {@code formula}
     * @throws NullPointerException  if {@code formula}, {@code order}, or {@code range} is null
     */
    public Stream<T> streamCandidates(final NegationNormalFormula<T> formula, final Order order, final Range<T> range) {
        Objects.requireNonNull(formula, "formula");
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(range, "range");

        final Range<T> narrowedRange = range.intersection(formula.range());

        // The start is checked only here once. The range of every operand is narrowed down from this range,
        // so that the range of every operand has the start if this range has the start.
        // The empty range has no ends, but it needs no start, as nothing is streamed in it.
        if (!narrowedRange.isEmpty()) {
            if (order == Order.FROM_EARLIEST_TO_LATEST) {
                if (!narrowedRange.lower().isPresent()) {
                    throw new IllegalArgumentException("range is unbounded at the lower end: " + narrowedRange);
                }
            } else if (order == Order.FROM_LATEST_TO_EARLIEST) {
                if (!narrowedRange.upper().isPresent()) {
                    throw new IllegalArgumentException("range is unbounded at the upper end: " + narrowedRange);
                }
            } else {
                throw new IllegalArgumentException("invalid order: " + order);
            }
        }

        return this.streamCandidatesInNarrowedRange(formula, order, narrowedRange);
    }

    // |range| must be already narrowed down by the range of |formula|.
    private Stream<T> streamCandidatesInNarrowedRange(final NegationNormalFormula<T> formula, final Order order, final Range<T> range) {
        if (range.isEmpty()) {
            return Stream.<T>empty();
        }

        if (formula instanceof NegationNormalOr) {
            final ArrayList<NegationNormalFormula<T>> branches = new ArrayList<>();
            collectBranches((NegationNormalOr<T>) formula, branches);

            final ArrayList<Stream<T>> streams = new ArrayList<>();
            for (final NegationNormalFormula<T> branch : branches) {
                streams.add(this.streamCandidatesInNarrowedRange(branch, order, range.intersection(branch.range())));
            }
            return OrderedStreams.merge(streams, order);
        }

        // Possible optimization: one of the "or" operands of an "and" could be the source of the candidates instead,
        // with the atoms of the "and" passed down into each branch of the "or". For example,
        // "day_of_month = 20 AND (month = 1 OR month = 7)" could stream only January 20 and July 20 every year.
        final ArrayList<Atom<T>> atoms = new ArrayList<>();
        collectAtoms(formula, atoms);
        final Conjunction<T> conjunction = Conjunction.of(atoms);

        if (!this.candidateStreamer.isApplicableTo(conjunction, order)) {
            throw new IllegalArgumentException("candidateStreamer is not applicable to the conjunction: " + conjunction);
        }
        // The caller of CandidateStreamer is responsible for narrowing down the range by Conjunction#range().
        // |range| is already narrowed down by the range of |formula|, which is within the range of |conjunction|,
        // as |conjunction| consists of some of the atoms that |formula| requires.
        return this.candidateStreamer.streamCandidates(conjunction, order, range);
    }

    // The branches of an "or" include the operands of the "or"s nested in it, so that "f1 OR f2 OR f3", which is
    // "(f1 OR f2) OR f3" from Formula#or(), merges the streams of f1, f2, and f3 at once. Otherwise, the stream of
    // f1 and f2 would be merged first, and then merged with f3. A value would pass through as many merges
    // as the depth of the nesting.
    private static <T extends Comparable<? super T>> void collectBranches(
            final NegationNormalOr<T> or,
            final List<NegationNormalFormula<T>> collected) {
        for (final NegationNormalFormula<T> operand : or.operands()) {
            if (operand instanceof NegationNormalOr) {
                collectBranches((NegationNormalOr<T>) operand, collected);
            } else {
                collected.add(operand);
            }
        }
    }

    // The atoms of an "and" include the atoms of the "and"s nested in it, so that "year = 2024 AND month = 9 AND
    // day_of_month = 29", which is "(year = 2024 AND month = 9) AND day_of_month = 29" from Formula#and(),
    // makes one conjunction in which a CandidateStreamer can find the year, the month, and the day.
    //
    // The other formulae, such as "or"s, are skipped. Skipping them makes the conjunction match more values,
    // which are filtered afterwards.
    private static <T extends Comparable<? super T>> void collectAtoms(
            final NegationNormalFormula<T> formula,
            final List<Atom<T>> collected) {
        if (formula instanceof Atom) {
            collected.add((Atom<T>) formula);
        } else if (formula instanceof NegationNormalAnd) {
            for (final NegationNormalFormula<T> operand : ((NegationNormalAnd<T>) formula).operands()) {
                collectAtoms(operand, collected);
            }
        }
    }

    private final CandidateStreamer<T> candidateStreamer;
}
