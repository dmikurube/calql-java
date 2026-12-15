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
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;
import org.theatime.calql.query.SourceStreamer;

/**
 * Chooses a {@link SourceStreamer} for each {@link Conjunction} of date atoms.
 */
public final class DefaultDateSourceStreamer implements SourceStreamer<LocalDate> {
    private DefaultDateSourceStreamer() {
        this.exactDateStreamer = ExactDateSourceStreamer.of();
        this.yearMonthDayStreamer = YearMonthDaySourceStreamer.of();
        this.naiveStreamer = NaiveDateSourceStreamer.of();
    }

    /**
     * Returns a new streamer that uses the first applicable implementation in the following order.
     *
     * <ol>
     * <li>{@link ExactDateSourceStreamer} for explicitly listed dates
     * <li>{@link YearMonthDaySourceStreamer} for separately listed years, months, and days of the month
     * <li>{@link NaiveDateSourceStreamer} for all other conjunctions
     * </ol>
     *
     * @return a new streamer
     */
    public static DefaultDateSourceStreamer of() {
        return new DefaultDateSourceStreamer();
    }

    @Override
    public Stream<LocalDate> sourceStreamFrom(
            final Conjunction<LocalDate> conjunction,
            final Order order,
            final Range<LocalDate> range) {
        Objects.requireNonNull(conjunction, "conjunction");
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(range, "range");

        if (this.exactDateStreamer.isApplicableTo(conjunction, order)) {
            return this.exactDateStreamer.sourceStreamFrom(conjunction, order, range);
        }

        if (this.yearMonthDayStreamer.isApplicableTo(conjunction, order)) {
            return this.yearMonthDayStreamer.sourceStreamFrom(conjunction, order, range);
        }

        // Last resort -- iterate all dates naively.
        return this.naiveStreamer.sourceStreamFrom(conjunction, order, range);
    }

    @Override
    public boolean isApplicableTo(
            final Conjunction<LocalDate> conjunction,
            final Order order) {
        Objects.requireNonNull(conjunction, "conjunction");
        Objects.requireNonNull(order, "order");

        return true;
    }

    private final ExactDateSourceStreamer exactDateStreamer;

    private final YearMonthDaySourceStreamer yearMonthDayStreamer;

    private final NaiveDateSourceStreamer naiveStreamer;
}
