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
import java.util.Objects;
import java.util.stream.Stream;
import org.theatime.calql.query.CandidateStreamer;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

/**
 * Chooses a {@link CandidateStreamer} for each {@link Conjunction} of date atoms.
 */
public final class DefaultDateCandidateStreamer implements CandidateStreamer<LocalDate> {
    private DefaultDateCandidateStreamer() {
        this.exactDateStreamer = ExactDateCandidateStreamer.of();
        this.yearMonthDayStreamer = YearMonthDayCandidateStreamer.of();
        this.naiveStreamer = NaiveDateCandidateStreamer.of();
    }

    /**
     * Returns a new {@link DefaultDateCandidateStreamer} that uses the first applicable implementation in the following order.
     *
     * <ol>
     * <li>{@link ExactDateCandidateStreamer} for explicitly listed dates
     * <li>{@link YearMonthDayCandidateStreamer} for separately listed years, months, and days of the month
     * <li>{@link NaiveDateCandidateStreamer} for all other conjunctions
     * </ol>
     *
     * @return a new {@link DefaultDateCandidateStreamer}
     */
    public static DefaultDateCandidateStreamer of() {
        return new DefaultDateCandidateStreamer();
    }

    @Override
    public Stream<LocalDate> streamCandidates(
            final Conjunction<LocalDate> conjunction,
            final Order order,
            final Range<LocalDate> range) {
        Objects.requireNonNull(conjunction, "conjunction");
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(range, "range");

        if (this.exactDateStreamer.isApplicableTo(conjunction, order)) {
            return this.exactDateStreamer.streamCandidates(conjunction, order, range);
        }

        if (this.yearMonthDayStreamer.isApplicableTo(conjunction, order)) {
            return this.yearMonthDayStreamer.streamCandidates(conjunction, order, range);
        }

        // Last resort -- iterate all dates naively.
        return this.naiveStreamer.streamCandidates(conjunction, order, range);
    }

    @Override
    public boolean isApplicableTo(
            final Conjunction<LocalDate> conjunction,
            final Order order) {
        Objects.requireNonNull(conjunction, "conjunction");
        Objects.requireNonNull(order, "order");

        return true;
    }

    private final ExactDateCandidateStreamer exactDateStreamer;

    private final YearMonthDayCandidateStreamer yearMonthDayStreamer;

    private final NaiveDateCandidateStreamer naiveStreamer;
}
