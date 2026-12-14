/*
 * Copyright 2021-2026 Dai MIKURUBE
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

import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A logical conjunction is the "and" of a set of atoms. The conjunction is represented as a {@link Set} of atoms.
 *
 * <p>Example: {@code a1 AND a2 AND a3 AND a4}
 *
 * <p>Duplicated atoms are removed when the conjunction is built.
 *
 * <p>The order of its atoms does not matter to its equality, as it is a {@link Set}.
 * On the other hand, it iterates over its atoms in the order in which they first appear.
 *
 * <p>Note that an empty {@link Conjunction} "equals" an empty {@link DisjunctiveNormalFormula}, which means
 * {@code Conjunction.of().equals(DisjunctiveNormalFormula.of())} is {@code true} as both are empty {@link Set}s,
 * while an empty conjunction is evaluated as {@code true}, and an empty DNF logically represents {@code false}.
 *
 * @param <T> the type of values that this conjunction is evaluated on
 */
public final class Conjunction<T extends Comparable<? super T>> extends AbstractSet<Atom<T>> implements Predicate<T> {
    private Conjunction(final Collection<Atom<T>> atoms) {
        Objects.requireNonNull(atoms, "atoms");

        // LinkedHashSet removes duplicated atoms, and keeps the order in which they first appear,
        // so that iterating over the atoms, and toString(), are stable.
        //
        // Set.copyOf() is not used, as its iteration order is unspecified.
        final LinkedHashSet<Atom<T>> copiedAtoms = new LinkedHashSet<>();
        for (final Atom<T> atom : atoms) {
            copiedAtoms.add(Objects.requireNonNull(atom, "atoms contains null"));
        }
        this.atoms = Collections.unmodifiableSet(copiedAtoms);

        Range<T> range = Range.whole();
        for (final Atom<T> atom : this.atoms) {
            range = range.intersection(atom.range());
        }
        this.range = range;
    }

    /**
     * Returns the conjunction of {@code atoms}.
     *
     * <p>Duplicated atoms are removed. The conjunction of no atoms is true.
     *
     * @param <T>  the type of values that the conjunction is evaluated on
     * @param atoms  the atoms to "and", not null, and not containing null
     * @return the conjunction of {@code atoms}
     * @throws NullPointerException  if {@code atoms} is null, or contains null
     */
    public static <T extends Comparable<? super T>> Conjunction<T> of(final Collection<Atom<T>> atoms) {
        return new Conjunction<T>(atoms);
    }

    /**
     * Returns the conjunction of {@code atoms}.
     *
     * <p>Duplicated atoms are removed. The conjunction of no atoms is true.
     *
     * @param <T>  the type of values that the conjunction is evaluated on
     * @param atoms  the atoms to "and", not null, and not containing null
     * @return the conjunction of {@code atoms}
     * @throws NullPointerException  if {@code atoms} is null, or contains null
     */
    @SafeVarargs
    public static <T extends Comparable<? super T>> Conjunction<T> of(final Atom<T>... atoms) {
        return of(Arrays.asList(atoms));
    }

    /**
     * Returns a new conjunction of the atoms of this conjunction and {@code additionalAtoms}.
     *
     * <p>This conjunction is not changed. Duplicated atoms are removed, and the atoms of this conjunction come first.
     *
     * @param additionalAtoms  the atoms to add, not null, and not containing null
     * @return a new conjunction of the atoms of this conjunction and {@code additionalAtoms}
     * @throws NullPointerException  if {@code additionalAtoms} is null, or contains null
     */
    public Conjunction<T> with(final Collection<Atom<T>> additionalAtoms) {
        final ArrayList<Atom<T>> newAtoms = new ArrayList<>(this.atoms);
        newAtoms.addAll(additionalAtoms);
        return new Conjunction<T>(newAtoms);
    }

    /**
     * Returns a new conjunction of the atoms of this conjunction and {@code additionalAtoms}.
     *
     * <p>This conjunction is not changed. Duplicated atoms are removed, and the atoms of this conjunction come first.
     *
     * @param additionalAtoms  the atoms to add, not null, and not containing null
     * @return a new conjunction of the atoms of this conjunction and {@code additionalAtoms}
     * @throws NullPointerException  if {@code additionalAtoms} is null, or contains null
     */
    @SafeVarargs
    public final Conjunction<T> with(final Atom<T>... additionalAtoms) {
        return this.with(Arrays.asList(additionalAtoms));
    }

    /**
     * Streams the values that satisfy this conjunction, in {@code order}.
     *
     * <p>This method is intended for trying out and testing {@link SourceStreamer} implementations.
     * It may change or be removed in a future release without preserving backward compatibility.
     *
     * <p>It streams the candidates of the values in {@link #range()} from {@code sourceStreamer},
     * and filters them by this conjunction.
     * The result is correct as long as {@code sourceStreamer} does not miss any values that satisfy this conjunction.
     *
     * @param sourceStreamer  the streamer of the candidates of the values, not null
     * @param order  the order of the values to stream, not null
     * @return the values that satisfy this conjunction, in {@code order}
     * @throws IllegalArgumentException  if {@code sourceStreamer} rejects this conjunction, {@link #range()},
     *   or {@code order}
     */
    public Stream<T> streamBy(
            final SourceStreamer<T> sourceStreamer,
            final Order order) {
        // Generate the efficient "source" stream based on Conjunction (this, itself) -- sourceStreamFrom(this)
        // Finalize the "source" stream with filtering by Conjunction (this, itself) -- filter(this)
        return sourceStreamer.sourceStreamFrom(this, order, this.range).filter(this);
    }

    /**
     * Returns a range that contains all the values that this conjunction should match.
     *
     * <p>It is the intersection of the ranges of its atoms. Note that it may also contain values that this conjunction
     * does not match, like {@link Atom#range()}.
     *
     * @return a range that contains all the values that this conjunction should match
     */
    public Range<T> range() {
        return this.range;
    }

    @Override
    public Iterator<Atom<T>> iterator() {
        return this.atoms.iterator();
    }

    @Override
    public int size() {
        return this.atoms.size();
    }

    @Override
    public boolean contains(final Object object) {
        return this.atoms.contains(object);
    }

    /**
     * Tests whether non-null {@code target} satisfies all the atoms in this conjunction.
     *
     * <p>It returns true if this conjunction has no atoms, as the empty conjunction is true.
     *
     * @param target  the value to test, not null
     * @return true if {@code target} satisfies all the atoms
     * @throws NullPointerException  if {@code target} is null
     */
    @Override
    public boolean test(final T target) {
        Objects.requireNonNull(target, "target");
        for (final Atom<T> atom : this.atoms) {
            if (!atom.test(target)) {
                return false;
            }
        }
        return true;
    }

    // Conjunction does not override Predicate#negate() on purpose, unlike Formula#negate().
    // Its negate() now returns a Predicate that is neither a conjunction nor a formula.
    //
    // A conjunction is a term of a DNF for SourceStreamer to read,
    // and formulae are built and negated with Formula and Atom, so that negating a conjunction is rarely needed.
    //
    // If it is needed, negate() would be overridden like below, as NOT (a1 AND a2) is (NOT a1) OR (NOT a2),
    // and the empty conjunction, which is true, is negated to the empty "or", which is false.
    // Overriding negate() later keeps compatibility, as javac generates a bridge method that returns Predicate.
    //
    // A DNF of conjunctions of one atom each, such as {(NOT a1), (NOT a2)}, would fit the negation better,
    // but it cannot be the return type, as DisjunctiveNormalFormula is not a Predicate.
    //
    // @Override
    // public NegationNormalFormula<T> negate() {
    //     return NegationNormalOr.of(
    //             this.atoms.stream().map(atom -> atom.negateInNegationNormalForm()).collect(Collectors.toList()));
    // }

    // Conjunction does not overload Predicate#and(Predicate) and Predicate#or(Predicate) either,
    // unlike Formula#and(Formula) and Formula#or(Formula).
    // Its and() and or() now return a Predicate that is neither a conjunction nor a formula, like its negate().
    //
    // The "and" of conjunctions is already available by with(), which returns a conjunction,
    // as a conjunction is a collection of atoms.
    // The "or" of conjunctions is available by DisjunctiveNormalFormula.of(), which returns a DNF.
    //
    // If they are needed, and() and or() would be overloaded to return a conjunction and a DNF.
    // Unlike negate(), DisjunctiveNormalFormula can be the return type of or(),
    // as an overload is not bound to the return type of Predicate#or(Predicate).

    @Override
    public String toString() {
        return this.atoms.stream().map(Object::toString).collect(Collectors.joining(" AND ", "(", ")"));
    }

    private final Set<Atom<T>> atoms;

    private final Range<T> range;
}
