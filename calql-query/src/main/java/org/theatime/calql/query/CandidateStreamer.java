/*
 * Copyright 2024-2026 Dai MIKURUBE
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

import java.util.stream.Stream;

/**
 * Streams candidate values for a conjunction. The caller filters the candidates afterwards.
 * See {@link DefaultQueryOptimizer} and {@link Conjunction#streamBy(CandidateStreamer, Order)}.
 *
 * <p>An implementation can stream fewer candidates by looking at the atoms in the conjunction,
 * such as only the dates of {@link org.theatime.calql.query.date.EitherDate} instead of all the dates.
 * It must not miss any values in the given range that satisfy the conjunction, as filtering afterwards cannot bring
 * them back.
 *
 * @param <T> the type of values to stream
 */
public interface CandidateStreamer<T extends Comparable<? super T>> {
    /**
     * Streams the candidates of the values in {@code range} that may satisfy {@code conjunction}, in {@code order}.
     *
     * <p>The stream must contain all the values in {@code range} that satisfy {@code conjunction}.
     * The stream may also contain values in {@code range} that do not satisfy {@code conjunction},
     * but the stream must not contain values out of {@code range}.
     * The values in the stream must be in {@code order}, without duplicates.
     *
     * <p>The caller is responsible for narrowing {@code range} down, such as by {@link Conjunction#range()}.
     * A {@link CandidateStreamer} can rely on this even when supplied by the user.
     * Without this narrowing, streaming the candidates could take much longer or never end.
     *
     * @param conjunction  the conjunction to stream the candidates for, not null
     * @param order  the order of the values to stream, not null
     * @param range  the range of the values to stream, not null
     * @return the candidates of the values in {@code range} that may satisfy {@code conjunction}, in {@code order}
     * @throws IllegalArgumentException  if {@link #isApplicableTo(Conjunction, Order)} returns false for
     *   {@code conjunction} and {@code order}, or if this implementation needs a value to start from,
     *   but {@code range} is unbounded at the end to start from
     * @throws NullPointerException  if {@code conjunction}, {@code order}, or {@code range} is null
     */
    Stream<T> streamCandidates(Conjunction<T> conjunction, Order order, Range<T> range);

    /**
     * Returns true if this implementation can stream the candidates for {@code conjunction} in {@code order},
     * without missing any values that satisfy {@code conjunction}.
     *
     * <p>It returns false by default.
     *
     * <p>It does not take the range of the values to stream into account. For example,
     * {@link org.theatime.calql.query.date.NaiveDateCandidateStreamer} is always applicable,
     * but its {@link #streamCandidates(Conjunction, Order, Range)} throws {@link IllegalArgumentException}
     * if the range is unbounded at the end to start from.
     *
     * @param conjunction  the conjunction to stream the candidates for, not null
     * @param order  the order of the values to stream, not null
     * @return true if this implementation can stream the candidates for {@code conjunction} in {@code order}
     */
    default boolean isApplicableTo(Conjunction<T> conjunction, Order order) {
        return false;
    }
}
