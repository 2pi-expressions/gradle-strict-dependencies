// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import com.twopiexpressions.humanizer.java.annotations.PackageAccess;

/**
 * What one source set inherits, configured inside {@code strictDependencies { sourceSet("name") { ... } }}.
 */
public final class SourceSetInheritance {
    /**
     * Name of the inheriting source set.
     */
    private final String name;

    /**
     * Extension that records and wires each inheritance.
     */
    private final StrictDependenciesExtension owner;

    /**
     * Creates the configuration scope for one source set.
     *
     * @param name name of the inheriting source set
     * @param owner extension that records and wires each inheritance
     */
    @PackageAccess(reason = "Only the extension creates the scope of a sourceSet block.")
    SourceSetInheritance(final String name, final StrictDependenciesExtension owner) {
        this.name = name;
        this.owner = owner;
    }

    /**
     * Returns the name of the inheriting source set.
     *
     * @return source-set name
     */
    public String getName() {
        return name;
    }

    /**
     * Makes this source set inherit each named source set's declarations and output.
     *
     * @param sourceSetNames names of the inherited source sets
     */
    public void inherits(final String... sourceSetNames) {
        for (final String parent : sourceSetNames) {
            owner.inherit(name, parent);
        }
    }
}
