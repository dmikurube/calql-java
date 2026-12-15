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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.theatime.calql.query.And;
import org.theatime.calql.query.Atom;
import org.theatime.calql.query.CandidateStreamer;
import org.theatime.calql.query.Conjunction;
import org.theatime.calql.query.Formula;
import org.theatime.calql.query.InvalidQueryException;
import org.theatime.calql.query.Not;
import org.theatime.calql.query.Or;
import org.theatime.calql.query.Order;
import org.theatime.calql.query.Range;

public class TestDateQueryEngine {
    @Test
    public void testExactDate() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        final Formula<LocalDate> formula = EitherYear.of(2024).and(EitherMonth.of(9)).and(EitherDayOfMonth.of(29));
        assertEquals(List.of(LocalDate.of(2024, 9, 29)), dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(List.of(LocalDate.of(2024, 9, 29)), dates(engine, formula, Order.FROM_LATEST_TO_EARLIEST, 10));
    }

    @Test
    public void testOrderAndLimit() {
        final DateQueryEngine engine = DateQueryEngine.builder()
                .range(Range.between(LocalDate.of(2001, 1, 1), LocalDate.of(2100, 12, 31)))
                .build();
        final Formula<LocalDate> formula = EitherMonth.of(2).and(EitherDayOfMonth.of(29));
        assertEquals(
                List.of(LocalDate.of(2004, 2, 29), LocalDate.of(2008, 2, 29), LocalDate.of(2012, 2, 29)),
                dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, 3));
        assertEquals(
                List.of(LocalDate.of(2096, 2, 29), LocalDate.of(2092, 2, 29), LocalDate.of(2088, 2, 29)),
                dates(engine, formula, Order.FROM_LATEST_TO_EARLIEST, 3));
        assertEquals(24, dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, 100).size());
        assertEquals(List.of(), dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, 0));
        assertEquals(24, dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, Long.MAX_VALUE).size());
    }

    @Test
    public void testOr() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        final Formula<LocalDate> formula = EitherYear.of(2024).and(EitherMonth.of(2)).and(EitherDayOfMonth.of(28, 29))
                .or(EitherDate.of(LocalDate.of(2030, 1, 1)))
                .or(EitherDate.of(LocalDate.of(2024, 2, 29)));
        final List<LocalDate> expected = List.of(
                LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2030, 1, 1));
        assertEquals(expected, dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(reversed(expected), dates(engine, formula, Order.FROM_LATEST_TO_EARLIEST, 10));
    }

    @Test
    public void testNot() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        final Formula<LocalDate> formula = EitherYear.of(2024).and(EitherMonth.of(12))
                .and(Not.of(EitherDayOfMonth.of(1).or(EitherDayOfWeek.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))));
        assertEquals(
                List.of(LocalDate.of(2024, 12, 2), LocalDate.of(2024, 12, 3), LocalDate.of(2024, 12, 4)),
                dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, 3));
        assertEquals(
                List.of(LocalDate.of(2024, 12, 31), LocalDate.of(2024, 12, 30), LocalDate.of(2024, 12, 27)),
                dates(engine, formula, Order.FROM_LATEST_TO_EARLIEST, 3));
    }

    @Test
    public void testWeekdaysExceptHolidays() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        final Formula<LocalDate> holidays = EitherDate.of(2024, 1, 1).or(EitherDate.of(2024, 1, 8));
        final Formula<LocalDate> formula = And.of(
                EitherYear.of(2024),
                EitherMonth.of(1),
                Not.of(EitherDayOfWeek.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)),
                Not.of(holidays));

        final List<LocalDate> expected = List.of(
                2, 3, 4, 5,
                9, 10, 11, 12,
                15, 16, 17, 18, 19,
                22, 23, 24, 25, 26,
                29, 30, 31).stream().map(day -> LocalDate.of(2024, 1, day)).collect(Collectors.toList());
        assertEquals(expected, dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, Long.MAX_VALUE));
        assertEquals(reversed(expected), dates(engine, formula, Order.FROM_LATEST_TO_EARLIEST, Long.MAX_VALUE));
    }

    @Test
    public void testExclusionOfManyMonthDays() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        final LocalDate start = LocalDate.of(2024, 1, 1);
        final ArrayList<LocalDate> excludedDates = new ArrayList<>();
        final ArrayList<Formula<LocalDate>> excludedMonthDays = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            final LocalDate date = start.plusDays(12L * i);
            excludedDates.add(date);
            excludedMonthDays.add(EitherMonth.of(date.getMonthValue()).and(EitherDayOfMonth.of(date.getDayOfMonth())));
        }

        // Negating the 30 pairs gives an "and" of 30 "or"s in NNF.
        // Expanding it to DNF would generate 2^30 combinations to query just one year.
        final Formula<LocalDate> formula = EitherYear.of(2024).and(Not.of(Or.of(excludedMonthDays)));
        final List<LocalDate> expected = start.datesUntil(start.plusYears(1))
                .filter(date -> !excludedDates.contains(date))
                .collect(Collectors.toList());
        assertEquals(expected, dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, Long.MAX_VALUE));
        assertEquals(reversed(expected), dates(engine, formula, Order.FROM_LATEST_TO_EARLIEST, Long.MAX_VALUE));
    }

    @Test
    public void testRangeOfTheEngine() {
        final DateQueryEngine engine = DateQueryEngine.builder()
                .range(Range.between(LocalDate.of(2024, 12, 30), LocalDate.of(2025, 1, 2)))
                .build();
        final Formula<LocalDate> formula = AfterYear.orEqualTo(2024);
        assertEquals(
                List.of(LocalDate.of(2024, 12, 30), LocalDate.of(2024, 12, 31), LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 2)),
                dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(
                List.of(LocalDate.of(2025, 1, 1)),
                dates(engine, EitherDate.of(LocalDate.of(2025, 1, 1)).or(EitherDate.of(LocalDate.of(2030, 1, 1))),
                      Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(List.of(), dates(engine, EitherYear.of(2030), Order.FROM_EARLIEST_TO_LATEST, 10));
    }

    @Test
    public void testEmptyRangeOfTheEngine() {
        final DateQueryEngine engine = DateQueryEngine.builder().range(Range.empty()).build();
        assertEquals(List.of(), dates(engine, BeforeYear.of(2024), Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(List.of(), dates(engine, AfterYear.of(2024), Order.FROM_LATEST_TO_EARLIEST, 10));
    }

    @Test
    public void testInfinitelyManyDates() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        assertEquals(
                List.of(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 2)),
                dates(engine, AfterYear.of(2024), Order.FROM_EARLIEST_TO_LATEST, 2));
        assertEquals(
                List.of(LocalDate.of(2023, 12, 31), LocalDate.of(2023, 12, 30)),
                dates(engine, BeforeYear.of(2024), Order.FROM_LATEST_TO_EARLIEST, 2));
    }

    @Test
    public void testNoStart() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        final DateQuery before = engine.where(BeforeYear.of(2024)).limit(10);
        assertThrows(InvalidQueryException.class, () -> before.orderBy(Order.FROM_EARLIEST_TO_LATEST).stream());
        assertThrows(InvalidQueryException.class, () -> engine.where(AfterYear.of(2024)).orderBy(Order.FROM_LATEST_TO_EARLIEST).limit(10).stream());
        // An "or" operand without the start makes the whole query without the start.
        assertThrows(InvalidQueryException.class, () -> engine.where(EitherYear.of(2024).or(BeforeYear.of(2000)))
                .orderBy(Order.FROM_EARLIEST_TO_LATEST).limit(10).stream());
        // It is an error even with the limit of zero.
        assertThrows(InvalidQueryException.class, () -> before.orderBy(Order.FROM_EARLIEST_TO_LATEST).limit(0).stream());

        // The query has the start in the other order.
        assertEquals(List.of(LocalDate.of(2023, 12, 31)), dates(engine, BeforeYear.of(2024), Order.FROM_LATEST_TO_EARLIEST, 1));

        // The range of the engine gives the start.
        final DateQueryEngine bounded = DateQueryEngine.builder()
                .range(Range.between(LocalDate.of(2000, 1, 1), LocalDate.of(2099, 12, 31)))
                .build();
        assertEquals(List.of(LocalDate.of(2000, 1, 1)), dates(bounded, BeforeYear.of(2024), Order.FROM_EARLIEST_TO_LATEST, 1));
        assertEquals(List.of(LocalDate.of(2099, 12, 31)), dates(bounded, AfterYear.of(2024), Order.FROM_LATEST_TO_EARLIEST, 1));

        // The empty range needs no start.
        assertEquals(List.of(), dates(engine, EitherYear.of(2024).and(EitherYear.of(2025)), Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(List.of(), dates(engine, Or.of(), Order.FROM_EARLIEST_TO_LATEST, 10));
    }

    @Test
    public void testNoStartIsCheckedBeforeStreaming() {
        final RecordingCandidateStreamer recording = new RecordingCandidateStreamer();
        final DateQueryEngine engine = DateQueryEngine.builder().candidateStreamer(recording).build();
        final DateQuery query = engine.where(BeforeYear.of(2024)).orderBy(Order.FROM_EARLIEST_TO_LATEST).limit(10);
        assertThrows(InvalidQueryException.class, query::stream);
        // The start is checked before calling CandidateStreamer.
        assertEquals(List.of(), recording.conjunctions);
    }

    @Test
    public void testOutOfLocalDate() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        assertOutOfLocalDate(engine, EitherYear.of(1_000_000_000));
        assertOutOfLocalDate(engine, AfterYear.of(999_999_999));
        assertOutOfLocalDate(engine, BeforeYear.of(Year.MIN_VALUE));
        assertOutOfLocalDate(engine, EitherYear.of(1_000_000_000).or(EitherYear.of(2024)));
        assertOutOfLocalDate(engine, EitherYear.of(1_000_000_000).and(EitherYear.of(2024)));
        assertOutOfLocalDate(engine, Not.of(BeforeYear.orEqualTo(999_999_999)));

        // A value that makes no bound is not an error.
        final DateQueryEngine bounded = DateQueryEngine.builder()
                .range(Range.between(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 3)))
                .build();
        final List<LocalDate> all = List.of(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 2), LocalDate.of(2024, 1, 3));
        assertEquals(all, dates(bounded, NeitherYear.of(1_000_000_000), Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(all, dates(bounded, Not.of(EitherYear.of(1_000_000_000)), Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(List.of(), dates(bounded, EitherMonth.of(13), Order.FROM_EARLIEST_TO_LATEST, 10));
    }

    @Test
    public void testBeyondLocalDateMax() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        // February 30 never exists, so that the stream goes through all the dates to LocalDate.MAX.
        final Stream<LocalDate> stream = engine
                .where(AfterYear.orEqualTo(Year.MAX_VALUE).and(EitherMonth.of(2)).and(EitherDayOfMonth.of(30)))
                .orderBy(Order.FROM_EARLIEST_TO_LATEST)
                .limit(1)
                .stream();
        assertThrows(DateTimeException.class, () -> stream.collect(Collectors.toList()));
    }

    @Test
    public void testNotSet() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        final DateQuery query = engine.where(EitherYear.of(2024));
        assertThrows(IllegalStateException.class, query::stream);
        assertThrows(IllegalStateException.class, () -> query.orderBy(Order.FROM_EARLIEST_TO_LATEST).stream());
        assertThrows(IllegalStateException.class, () -> query.limit(10).stream());
        // The state is checked before the start is checked.
        assertThrows(IllegalStateException.class, () -> engine.where(BeforeYear.of(2024)).orderBy(Order.FROM_EARLIEST_TO_LATEST).stream());
    }

    @Test
    public void testNegativeLimit() {
        final DateQuery query = DateQueryEngine.builder().build().where(EitherYear.of(2024));
        assertThrows(IllegalArgumentException.class, () -> query.limit(-1));
        assertThrows(IllegalArgumentException.class, () -> query.limit(Long.MIN_VALUE));
    }

    @Test
    public void testQueryIsImmutable() {
        final DateQueryEngine engine = DateQueryEngine.builder().build();
        final DateQuery base = engine.where(EitherYear.of(2024).and(EitherMonth.of(1)));
        final DateQuery ascending = base.orderBy(Order.FROM_EARLIEST_TO_LATEST);
        final DateQuery descending = base.orderBy(Order.FROM_LATEST_TO_EARLIEST);
        final DateQuery ascendingTwo = ascending.limit(2);
        final DateQuery ascendingThree = ascending.limit(3);

        assertEquals(List.of(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 2)), list(ascendingTwo));
        assertEquals(List.of(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 2), LocalDate.of(2024, 1, 3)), list(ascendingThree));
        assertEquals(List.of(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 1, 30)), list(descending.limit(2)));
        // The order is replaced by orderBy() again.
        assertEquals(List.of(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 1, 30)), list(ascendingTwo.orderBy(Order.FROM_LATEST_TO_EARLIEST)));
        // The limit is replaced by limit() again.
        assertEquals(List.of(LocalDate.of(2024, 1, 1)), list(ascendingThree.limit(1)));

        assertThrows(IllegalStateException.class, base::stream);
        assertThrows(IllegalStateException.class, ascending::stream);
        // A query can be streamed more than once.
        assertEquals(list(ascendingTwo), list(ascendingTwo));
    }

    @Test
    public void testBuilder() {
        final DateQueryEngine.Builder builder = DateQueryEngine.builder();
        assertSame(builder, builder.range(Range.atLeast(LocalDate.of(2024, 1, 1))));
        final DateQueryEngine first = builder.build();

        // The builder is mutable, even if the result is not used.
        builder.range(Range.atLeast(LocalDate.of(2025, 1, 1)));
        final DateQueryEngine second = builder.build();

        // Changing the builder does not change the engine built before.
        final Formula<LocalDate> formula = EitherDayOfMonth.of(1);
        assertEquals(List.of(LocalDate.of(2024, 1, 1)), dates(first, formula, Order.FROM_EARLIEST_TO_LATEST, 1));
        assertEquals(List.of(LocalDate.of(2025, 1, 1)), dates(second, formula, Order.FROM_EARLIEST_TO_LATEST, 1));
    }

    @Test
    public void testCandidateStreamer() {
        final RecordingCandidateStreamer recording = new RecordingCandidateStreamer();
        final DateQueryEngine.Builder builder = DateQueryEngine.builder();
        assertSame(builder, builder.candidateStreamer(recording));
        final DateQueryEngine engine = builder.build();

        final Atom<LocalDate> atom1 = EitherYear.of(2024);
        final Atom<LocalDate> atom2 = EitherMonth.of(2);
        final Atom<LocalDate> atom3 = EitherDayOfMonth.of(29);
        final Atom<LocalDate> atom4 = EitherDate.of(LocalDate.of(2030, 1, 1));
        assertEquals(
                List.of(LocalDate.of(2024, 2, 29), LocalDate.of(2030, 1, 1)),
                dates(engine, atom1.and(atom2).and(atom3).or(atom4), Order.FROM_EARLIEST_TO_LATEST, 10));
        assertEquals(List.of(Conjunction.of(atom1, atom2, atom3), Conjunction.of(atom4)), recording.conjunctions);
    }

    @Test
    public void testCandidateStreamerNotApplicable() {
        final DateQueryEngine engine = DateQueryEngine.builder().candidateStreamer(ExactDateCandidateStreamer.of()).build();
        assertEquals(
                List.of(LocalDate.of(2030, 1, 1)),
                dates(engine, EitherDate.of(LocalDate.of(2030, 1, 1)), Order.FROM_EARLIEST_TO_LATEST, 10));
        final DateQuery query = engine.where(EitherYear.of(2024)).orderBy(Order.FROM_EARLIEST_TO_LATEST).limit(10);
        assertThrows(IllegalArgumentException.class, query::stream);
    }

    @Test
    public void testNulls() {
        final DateQueryEngine.Builder builder = DateQueryEngine.builder();
        assertThrows(NullPointerException.class, () -> builder.range(null));
        assertThrows(NullPointerException.class, () -> builder.candidateStreamer(null));
        final DateQueryEngine engine = builder.build();
        assertThrows(NullPointerException.class, () -> engine.where(null));
        assertThrows(NullPointerException.class, () -> engine.where(EitherYear.of(2024)).orderBy(null));
    }

    @Test
    public void testRandomlyAgainstFullScan() {
        final Range<LocalDate> range = Range.between(LocalDate.of(2023, 11, 1), LocalDate.of(2025, 2, 28));
        final DateQueryEngine engine = DateQueryEngine.builder().range(range).build();
        final List<LocalDate> all = NaiveDateCandidateStreamer.of()
                .streamCandidates(Conjunction.of(), Order.FROM_EARLIEST_TO_LATEST, range).collect(Collectors.toList());

        final Random random = new Random(0L);
        for (int i = 0; i < 300; i++) {
            final Formula<LocalDate> formula = randomFormula(random, 3);
            final long limit = random.nextInt(4) == 0 ? Long.MAX_VALUE : random.nextInt(20);

            final List<LocalDate> expected = all.stream().filter(formula).collect(Collectors.toList());
            assertEquals(
                    expected.stream().limit(limit).collect(Collectors.toList()),
                    dates(engine, formula, Order.FROM_EARLIEST_TO_LATEST, limit),
                    formula::toString);
            assertEquals(
                    reversed(expected).stream().limit(limit).collect(Collectors.toList()),
                    dates(engine, formula, Order.FROM_LATEST_TO_EARLIEST, limit),
                    formula::toString);
        }
    }

    private static Formula<LocalDate> randomFormula(final Random random, final int depth) {
        final int kind = random.nextInt(depth > 0 ? 4 : 1);
        if (kind == 0) {
            return randomAtom(random);
        }
        if (kind == 1) {
            return Not.of(randomFormula(random, depth - 1));
        }
        final ArrayList<Formula<LocalDate>> operands = new ArrayList<>();
        final int size = random.nextInt(4);
        for (int i = 0; i < size; i++) {
            operands.add(randomFormula(random, depth - 1));
        }
        return kind == 2 ? And.of(operands) : Or.of(operands);
    }

    private static Atom<LocalDate> randomAtom(final Random random) {
        switch (random.nextInt(10)) {
            case 0:
                return EitherYear.of(2023 + random.nextInt(3));
            case 1:
                return EitherMonth.of(1 + random.nextInt(12), 1 + random.nextInt(12));
            case 2:
                return EitherDayOfMonth.of(1 + random.nextInt(31), 28 + random.nextInt(4));
            case 3:
                return EitherDayOfWeek.of(DayOfWeek.of(1 + random.nextInt(7)));
            case 4:
                return EitherDate.of(randomDate(random), randomDate(random));
            case 5:
                return random.nextBoolean() ? AfterYear.of(2023 + random.nextInt(3)) : BeforeYear.of(2023 + random.nextInt(3));
            case 6:
                return random.nextBoolean() ? AfterMonth.of(1 + random.nextInt(12)) : BeforeMonth.of(1 + random.nextInt(12));
            case 7:
                return random.nextBoolean() ? AfterDayOfMonth.of(1 + random.nextInt(31)) : BeforeDayOfMonth.of(1 + random.nextInt(31));
            case 8:
                return NeitherDate.of(randomDate(random));
            default:
                return AfterYear.orEqualTo(2024);
        }
    }

    private static LocalDate randomDate(final Random random) {
        return LocalDate.of(2023, 10, 1).plusDays(random.nextInt(550));
    }

    private static List<LocalDate> dates(final DateQueryEngine engine, final Formula<LocalDate> formula, final Order order, final long limit) {
        return list(engine.where(formula).orderBy(order).limit(limit));
    }

    private static List<LocalDate> list(final DateQuery query) {
        return query.stream().collect(Collectors.toList());
    }

    private static List<LocalDate> reversed(final List<LocalDate> dates) {
        final ArrayList<LocalDate> reversed = new ArrayList<>(dates);
        Collections.reverse(reversed);
        return reversed;
    }

    private static void assertOutOfLocalDate(final DateQueryEngine engine, final Formula<LocalDate> formula) {
        final InvalidQueryException ex = assertThrows(InvalidQueryException.class, () -> engine.where(formula));
        assertInstanceOf(DateTimeException.class, ex.getCause());
    }

    // Records the conjunctions given to it, and streams the candidates from DefaultDateCandidateStreamer.
    private static class RecordingCandidateStreamer implements CandidateStreamer<LocalDate> {
        @Override
        public Stream<LocalDate> streamCandidates(final Conjunction<LocalDate> conjunction, final Order order, final Range<LocalDate> range) {
            this.conjunctions.add(conjunction);
            return DefaultDateCandidateStreamer.of().streamCandidates(conjunction, order, range);
        }

        @Override
        public boolean isApplicableTo(final Conjunction<LocalDate> conjunction, final Order order) {
            return true;
        }

        private final ArrayList<Conjunction<LocalDate>> conjunctions = new ArrayList<>();
    }
}
