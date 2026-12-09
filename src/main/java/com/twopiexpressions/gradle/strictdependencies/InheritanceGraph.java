// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import com.twopiexpressions.humanizer.java.annotations.PackageAccess;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import org.gradle.api.GradleException;

/**
 * Which source sets inherit which, by name, kept free of cycles.
 */
@PackageAccess(reason = "The extension keeps its inheritance relation here; it is not part of the plugin's API.")
final class InheritanceGraph {
    /**
     * Each source set's directly inherited source sets, in declaration order.
     */
    private final LinkedHashMap<String, LinkedHashSet<String>> inherited = new LinkedHashMap<>();

    /**
     * Creates an empty relation.
     */
    @PackageAccess(reason = "Only the extension creates the relation.")
    InheritanceGraph() {
    }

    /**
     * Records that one source set inherits another.
     *
     * @param child name of the inheriting source set
     * @param parent name of the inherited source set
     *
     * @return whether the relation is new
     *
     * @throws GradleException when a name is blank or the relation would make a source set inherit itself
     */
    @PackageAccess(reason = "The extension records each inheritance that the build script declares.")
    boolean add(final String child, final String parent) {
        requireName(child);
        requireName(parent);
        if (withAncestors(parent).contains(child)) {
            throw new GradleException(
                "strictDependencies: source set '" + child + "' cannot inherit '" + parent + "', which already "
                + "inherits '" + child + "'."
            );
        }
        return inherited.computeIfAbsent(child, name -> new LinkedHashSet<>()).add(parent);
    }

    /**
     * Visits every recorded relation.
     *
     * @param action receives the inheriting and the inherited source set's names
     */
    @PackageAccess(reason = "The extension wires each relation once both source sets exist.")
    void forEach(final BiConsumer<String, String> action) {
        inherited.forEach((child, parents) -> parents.forEach(parent -> action.accept(child, parent)));
    }

    /**
     * Returns a source set's name followed by every source set it inherits, directly or not.
     *
     * @param name first source set
     *
     * @return names without repetition, nearest first
     */
    @PackageAccess(reason = "The extension collects the outputs that an inheritance brings.")
    Set<String> withAncestors(final String name) {
        final LinkedHashSet<String> visited = new LinkedHashSet<>();
        final Deque<String> pending = new ArrayDeque<>(List.of(name));
        while (!pending.isEmpty()) {
            final String current = pending.removeFirst();
            if (visited.add(current)) {
                pending.addAll(inherited.getOrDefault(current, new LinkedHashSet<>()));
            }
        }
        return visited;
    }

    /**
     * Fails when a relation names a source set that does not exist.
     *
     * @param names names of the project's source sets
     *
     * @throws GradleException naming the first missing source set
     */
    @PackageAccess(reason = "The extension checks the relation once the project is evaluated.")
    void requireAllIn(final Set<String> names) {
        forEach((child, parent) -> {
            for (final String name : List.of(child, parent)) {
                if (!names.contains(name)) {
                    throw new GradleException(
                        "strictDependencies: no source set is named '" + name + "', but an inheritance names it."
                    );
                }
            }
        });
    }

    /**
     * Requires a non-blank source-set name.
     *
     * @param name candidate name
     *
     * @throws GradleException when the name is blank
     */
    @PackageAccess(reason = "The extension checks the name that a sourceSet block configures.")
    static void requireName(final String name) {
        if (Objects.requireNonNull(name, "source set name").isBlank()) {
            throw new GradleException("strictDependencies: a source set name must not be blank.");
        }
    }
}
