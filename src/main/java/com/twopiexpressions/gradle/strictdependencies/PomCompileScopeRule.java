// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import java.util.Collection;
import org.gradle.api.artifacts.CacheableRule;
import org.gradle.api.artifacts.ComponentMetadataContext;
import org.gradle.api.artifacts.ComponentMetadataRule;
import org.gradle.api.artifacts.maven.PomModuleDescriptor;

/**
 * Keeps a POM-described module's dependencies off its consumers' compile classpaths.
 *
 * <p>A Maven POM's compile scope means both "this module needs it" and "its consumers get it", so it cannot say which
 * dependencies belong to the module's API. The rule therefore lets such a module pass on only itself. Gradle derives
 * a {@code compile} variant from the POM for compilation and a {@code runtime} variant for running; the rule empties
 * the dependencies of the first and leaves the second, its constraints and every module described by Gradle module
 * metadata unchanged. A consumer whose compiler needs one of those dependencies declares it directly.</p>
 *
 * <p>Gradle instantiates the rule for each module it resolves, so the class must be public.</p>
 */
@CacheableRule
public class PomCompileScopeRule implements ComponentMetadataRule {
    /**
     * Name of the variant that Gradle derives from a POM's compile scope.
     */
    private static final String POM_COMPILE_VARIANT = "compile";

    /**
     * Creates the stateless rule; Gradle calls this public constructor.
     */
    public PomCompileScopeRule() {
        // Gradle instantiates the rule; it holds no state.
    }

    /**
     * Empties the compile variant's dependencies when the module's metadata came from a POM.
     *
     * @param context metadata of the module being resolved
     */
    @Override
    public void execute(final ComponentMetadataContext context) {
        if (context.getDescriptor(PomModuleDescriptor.class) == null) return;
        context.getDetails().withVariant(
            POM_COMPILE_VARIANT, variant -> variant.withDependencies(Collection::clear)
        );
    }
}
