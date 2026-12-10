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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.theatime.calql.query.date.AfterDayOfMonth;
import org.theatime.calql.query.date.AfterMonth;
import org.theatime.calql.query.date.AfterYear;
import org.theatime.calql.query.date.BeforeDayOfMonth;
import org.theatime.calql.query.date.BeforeMonth;
import org.theatime.calql.query.date.BeforeYear;
import org.theatime.calql.query.date.DefaultDateSourceStreamer;
import org.theatime.calql.query.date.EitherDate;
import org.theatime.calql.query.date.EitherDayOfMonth;
import org.theatime.calql.query.date.EitherDayOfWeek;
import org.theatime.calql.query.date.EitherMonth;
import org.theatime.calql.query.date.EitherYear;
import org.theatime.calql.query.date.ExactDateSourceStreamer;
import org.theatime.calql.query.date.NaiveDateSourceStreamer;
import org.theatime.calql.query.date.NeitherDate;
import org.theatime.calql.query.date.NeitherDayOfMonth;

public class TestNegationNormalFormulaPlanner {
    @Test
    public void testOrStreamsOnlyInTheRangesOfItsOperands() {
        final NegationNormalFormula<LocalDate> formula =
                EitherYear.of(2024).and(EitherMonth.of(2)).or(EitherDate.of(2030, 1, 1)).toNegationNormalForm();
        final Range<LocalDate> range = Range.between(LocalDate.of(2020, 1, 1), LocalDate.of(2035, 12, 31));

        final ArrayList<LocalDate> expected = new ArrayList<>();
        for (LocalDate date = LocalDate.of(2024, 1, 1); date.getYear() == 2024; date = date.plusDays(1)) {
            expected.add(date);
        }
        expected.add(LocalDate.of(2030, 1, 1));
        assertEquals(expected, candidates(formula, Order.FROM_EARLIEST_TO_LATEST, range));

        final RecordingSourceStreamer recording = new RecordingSourceStreamer();
        NegationNormalFormulaPlanner.of(recording).sourceStreamFrom(formula, Order.FROM_EARLIEST_TO_LATEST, range);
        assertEquals(
                List.of(
                        Map.entry(
                                Conjunction.of(EitherYear.of(2024), EitherMonth.of(2)),
                                Range.between(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31))),
                        Map.entry(
                                Conjunction.of(EitherDate.of(2030, 1, 1)),
                                Range.between(LocalDate.of(2030, 1, 1), LocalDate.of(2030, 1, 1)))),
                recording.calls);
    }

    @Test
    public void testNestedAndsMakeOneConjunction() {
        // Formula#and() nests "and"s, such as "(year = 2024 AND month = 9) AND day_of_month = 29".
        final NegationNormalFormula<LocalDate> formula =
                EitherYear.of(2024).and(EitherMonth.of(9)).and(EitherDayOfMonth.of(29)).toNegationNormalForm();
        final RecordingSourceStreamer recording = new RecordingSourceStreamer();
        NegationNormalFormulaPlanner.of(recording).sourceStreamFrom(formula, Order.FROM_EARLIEST_TO_LATEST, Range.whole());
        assertEquals(
                List.of(Map.entry(
                        Conjunction.of(EitherYear.of(2024), EitherMonth.of(9), EitherDayOfMonth.of(29)),
                        yearOf(2024))),
                recording.calls);
    }

    @Test
    public void testNestedOrsAreMergedAtOnce() {
        // Formula#or() nests "or"s, such as "(year = 2024 OR year = 2026) OR year = 2028".
        final NegationNormalFormula<LocalDate> formula =
                EitherYear.of(2024).or(EitherYear.of(2026)).or(EitherYear.of(2028)).toNegationNormalForm();
        final RecordingSourceStreamer recording = new RecordingSourceStreamer();
        NegationNormalFormulaPlanner.of(recording).sourceStreamFrom(formula, Order.FROM_EARLIEST_TO_LATEST, Range.whole());
        assertEquals(
                List.of(
                        Map.entry(Conjunction.of(EitherYear.of(2024)), yearOf(2024)),
                        Map.entry(Conjunction.of(EitherYear.of(2026)), yearOf(2026)),
                        Map.entry(Conjunction.of(EitherYear.of(2028)), yearOf(2028))),
                recording.calls);
    }

    @Test
    public void testOrInAndNarrowsDownTheRange() {
        // The "or" in the "and" is left to filtering afterwards, but its range narrows down the range to stream.
        final NegationNormalFormula<LocalDate> formula =
                EitherDayOfMonth.of(20).and(EitherYear.of(2024).or(EitherYear.of(2025))).toNegationNormalForm();
        final RecordingSourceStreamer recording = new RecordingSourceStreamer();
        NegationNormalFormulaPlanner.of(recording).sourceStreamFrom(formula, Order.FROM_EARLIEST_TO_LATEST, Range.whole());
        assertEquals(
                List.of(Map.entry(
                        Conjunction.of(EitherDayOfMonth.of(20)),
                        Range.between(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 12, 31)))),
                recording.calls);
    }

    @Test
    public void testOperandsOutOfTheRangeAreNotStreamed() {
        final NegationNormalFormula<LocalDate> formula =
                EitherYear.of(2024).or(EitherYear.of(2030)).toNegationNormalForm();
        final RecordingSourceStreamer recording = new RecordingSourceStreamer();
        NegationNormalFormulaPlanner.of(recording).sourceStreamFrom(
                formula, Order.FROM_EARLIEST_TO_LATEST, Range.atLeast(LocalDate.of(2025, 1, 1)));
        assertEquals(List.of(Map.entry(Conjunction.of(EitherYear.of(2030)), yearOf(2030))), recording.calls);
    }

    @Test
    public void testEmptyAndAndEmptyOr() {
        final Range<LocalDate> range = Range.between(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1));
        assertEquals(
                List.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1)),
                candidates(NegationNormalAnd.<LocalDate>of(), Order.FROM_EARLIEST_TO_LATEST, range));
        assertEquals(List.of(), candidates(NegationNormalOr.<LocalDate>of(), Order.FROM_EARLIEST_TO_LATEST, range));

        // The empty "or" is false, even in the range that is unbounded at the start, as nothing is to be streamed.
        assertEquals(List.of(), candidates(NegationNormalOr.<LocalDate>of(), Order.FROM_EARLIEST_TO_LATEST, Range.whole()));
    }

    @Test
    public void testDuplicatesAreRemoved() {
        final NegationNormalFormula<LocalDate> formula = EitherDate.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29))
                .or(EitherDate.of(LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1))).toNegationNormalForm();
        assertEquals(
                List.of(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1)),
                candidates(formula, Order.FROM_EARLIEST_TO_LATEST, Range.whole()));
        assertEquals(
                List.of(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 2, 29), LocalDate.of(2024, 2, 28)),
                candidates(formula, Order.FROM_LATEST_TO_EARLIEST, Range.whole()));
    }

    @Test
    public void testUnboundedAtTheOtherEnd() {
        final NegationNormalFormula<LocalDate> formula =
                EitherMonth.of(2).and(EitherDayOfMonth.of(29)).or(EitherDayOfMonth.of(31).and(EitherMonth.of(12))).toNegationNormalForm();
        assertEquals(
                List.of(
                        LocalDate.of(2024, 2, 29),
                        LocalDate.of(2024, 12, 31),
                        LocalDate.of(2025, 12, 31),
                        LocalDate.of(2026, 12, 31),
                        LocalDate.of(2027, 12, 31),
                        LocalDate.of(2028, 2, 29)),
                NegationNormalFormulaPlanner.of(DefaultDateSourceStreamer.of())
                        .sourceStreamFrom(formula, Order.FROM_EARLIEST_TO_LATEST, Range.atLeast(LocalDate.of(2024, 1, 1)))
                        .filter(formula).limit(6).collect(Collectors.toList()));
        assertEquals(
                List.of(LocalDate.of(2023, 12, 31), LocalDate.of(2022, 12, 31), LocalDate.of(2021, 12, 31), LocalDate.of(2020, 12, 31)),
                NegationNormalFormulaPlanner.of(DefaultDateSourceStreamer.of())
                        .sourceStreamFrom(formula, Order.FROM_LATEST_TO_EARLIEST, Range.atMost(LocalDate.of(2024, 1, 1)))
                        .filter(formula).limit(4).collect(Collectors.toList()));
    }

    @Test
    public void testUnboundedAtTheStart() {
        assertNoStart(EitherMonth.of(2), Order.FROM_EARLIEST_TO_LATEST, Range.atMost(LocalDate.of(2024, 12, 31)));
        assertNoStart(EitherMonth.of(2), Order.FROM_LATEST_TO_EARLIEST, Range.atLeast(LocalDate.of(2024, 1, 1)));

        // One operand without the start makes the whole "or" without the start.
        assertNoStart(
                EitherDate.of(2024, 2, 29).or(EitherMonth.of(2)).toNegationNormalForm(),
                Order.FROM_EARLIEST_TO_LATEST,
                Range.whole());

        // The range of the formula gives the start.
        assertEquals(
                List.of(LocalDate.of(2024, 2, 29)),
                candidates(EitherDate.of(2024, 2, 29), Order.FROM_EARLIEST_TO_LATEST, Range.whole()));
        assertEquals(
                366,
                candidates(EitherYear.of(2024).and(EitherMonth.of(2)).toNegationNormalForm(), Order.FROM_LATEST_TO_EARLIEST, Range.whole()).size());
    }

    @Test
    public void testNotApplicable() {
        final NegationNormalFormulaPlanner<LocalDate> planner = NegationNormalFormulaPlanner.of(ExactDateSourceStreamer.of());
        assertEquals(
                List.of(LocalDate.of(2024, 2, 29)),
                planner.sourceStreamFrom(EitherDate.of(2024, 2, 29), Order.FROM_EARLIEST_TO_LATEST, Range.whole())
                        .collect(Collectors.toList()));
        assertThrows(
                IllegalArgumentException.class,
                () -> planner.sourceStreamFrom(
                        EitherDate.of(2024, 2, 29).or(EitherYear.of(2024)).toNegationNormalForm(),
                        Order.FROM_EARLIEST_TO_LATEST,
                        Range.whole()));

        // The planner does not call a streamer that is not applicable, even if the streamer would not reject the call.
        final RecordingSourceStreamer notApplicable = new RecordingSourceStreamer() {
            @Override
            public boolean isApplicableTo(final Conjunction<LocalDate> conjunction, final Order order) {
                return false;
            }
        };
        assertThrows(
                IllegalArgumentException.class,
                () -> NegationNormalFormulaPlanner.of(notApplicable).sourceStreamFrom(
                        EitherYear.of(2024), Order.FROM_EARLIEST_TO_LATEST, Range.whole()));
        assertEquals(List.of(), notApplicable.calls);
    }

    @Test
    public void testNulls() {
        final NegationNormalFormulaPlanner<LocalDate> planner = NegationNormalFormulaPlanner.of(DefaultDateSourceStreamer.of());
        assertThrows(NullPointerException.class, () -> NegationNormalFormulaPlanner.<LocalDate>of(null));
        assertThrows(NullPointerException.class, () -> planner.sourceStreamFrom(null, Order.FROM_EARLIEST_TO_LATEST, Range.whole()));
        assertThrows(NullPointerException.class, () -> planner.sourceStreamFrom(EitherYear.of(2024), null, Range.whole()));
        assertThrows(NullPointerException.class, () -> planner.sourceStreamFrom(EitherYear.of(2024), Order.FROM_EARLIEST_TO_LATEST, null));
    }

    @Test
    public void testRandomlyAgainstFullScan() {
        final Range<LocalDate> range = Range.between(LocalDate.of(2023, 11, 1), LocalDate.of(2025, 2, 28));
        final List<LocalDate> all = NaiveDateSourceStreamer.of()
                .sourceStreamFrom(Conjunction.of(), Order.FROM_EARLIEST_TO_LATEST, range).collect(Collectors.toList());

        final Random random = new Random(0L);
        for (int i = 0; i < 500; i++) {
            final NegationNormalFormula<LocalDate> formula = randomFormula(random, 3);

            final List<LocalDate> ascending = candidates(formula, Order.FROM_EARLIEST_TO_LATEST, range);
            for (int j = 0; j < ascending.size(); j++) {
                assertTrue(range.contains(ascending.get(j)), formula::toString);
                if (j > 0) {
                    assertTrue(ascending.get(j - 1).isBefore(ascending.get(j)), formula::toString);
                }
            }

            final List<LocalDate> expected = all.stream().filter(formula).collect(Collectors.toList());
            assertEquals(expected, ascending.stream().filter(formula).collect(Collectors.toList()), formula::toString);

            final ArrayList<LocalDate> reversed = new ArrayList<>(ascending);
            Collections.reverse(reversed);
            assertEquals(reversed, candidates(formula, Order.FROM_LATEST_TO_EARLIEST, range), formula::toString);
        }
    }

    private static NegationNormalFormula<LocalDate> randomFormula(final Random random, final int depth) {
        final int kind = random.nextInt(depth > 0 ? 4 : 2);
        if (kind < 2) {
            final Atom<LocalDate> atom = randomAtom(random);
            return random.nextBoolean() ? atom : atom.negate();
        }
        final ArrayList<NegationNormalFormula<LocalDate>> operands = new ArrayList<>();
        final int size = random.nextInt(4);
        for (int i = 0; i < size; i++) {
            operands.add(randomFormula(random, depth - 1));
        }
        return kind == 2 ? NegationNormalAnd.of(operands) : NegationNormalOr.of(operands);
    }

    private static Atom<LocalDate> randomAtom(final Random random) {
        switch (random.nextInt(11)) {
            case 0:
                return EitherYear.of(2023 + random.nextInt(3));
            case 1:
                return EitherMonth.of(1 + random.nextInt(12), 1 + random.nextInt(12));
            case 2:
                return EitherDayOfMonth.of(1 + random.nextInt(31), 28 + random.nextInt(4));
            case 3:
                return NeitherDayOfMonth.of(1 + random.nextInt(31));
            case 4:
                return EitherDayOfWeek.of(DayOfWeek.of(1 + random.nextInt(7)));
            case 5:
                return EitherDate.of(randomDate(random), randomDate(random));
            case 6:
                return NeitherDate.of(randomDate(random));
            case 7:
                return random.nextBoolean() ? AfterYear.of(2023 + random.nextInt(3)) : BeforeYear.of(2023 + random.nextInt(3));
            case 8:
                return random.nextBoolean() ? AfterMonth.of(1 + random.nextInt(12)) : BeforeMonth.of(1 + random.nextInt(12));
            case 9:
                return random.nextBoolean() ? AfterDayOfMonth.of(1 + random.nextInt(31)) : BeforeDayOfMonth.of(1 + random.nextInt(31));
            default:
                return AfterYear.orEqualTo(2024);
        }
    }

    private static LocalDate randomDate(final Random random) {
        return LocalDate.of(2023, 10, 1).plusDays(random.nextInt(550));
    }

    private static List<LocalDate> candidates(final NegationNormalFormula<LocalDate> formula, final Order order, final Range<LocalDate> range) {
        return NegationNormalFormulaPlanner.of(DefaultDateSourceStreamer.of())
                .sourceStreamFrom(formula, order, range).collect(Collectors.toList());
    }

    private static Range<LocalDate> yearOf(final int year) {
        return Range.between(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
    }

    private static void assertNoStart(final NegationNormalFormula<LocalDate> formula, final Order order, final Range<LocalDate> range) {
        final RecordingSourceStreamer recording = new RecordingSourceStreamer();
        assertThrows(
                IllegalArgumentException.class,
                () -> NegationNormalFormulaPlanner.of(recording).sourceStreamFrom(formula, order, range));
        // The start is checked before any streamer is called.
        assertEquals(List.of(), recording.calls);
    }

    // Records the conjunctions and the ranges given to it, and streams the candidates from DefaultDateSourceStreamer.
    private static class RecordingSourceStreamer implements SourceStreamer<LocalDate> {
        @Override
        public Stream<LocalDate> sourceStreamFrom(final Conjunction<LocalDate> conjunction, final Order order, final Range<LocalDate> range) {
            this.calls.add(Map.entry(conjunction, range));
            return DefaultDateSourceStreamer.of().sourceStreamFrom(conjunction, order, range);
        }

        @Override
        public boolean isApplicableTo(final Conjunction<LocalDate> conjunction, final Order order) {
            return true;
        }

        private final ArrayList<Map.Entry<Conjunction<LocalDate>, Range<LocalDate>>> calls = new ArrayList<>();
    }
}
