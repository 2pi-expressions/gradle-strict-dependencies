// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.ConfigurationContainer;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;

/**
 * Lets each Java source set compile against what it declares and what those declarations pass on, at the versions
 * it runs with.
 *
 * <p>The plugin waits for Gradle's {@code java-base} plugin, so consumers may list the plugins in either order. It
 * makes these changes:</p>
 *
 * <ul>
 *   <li>a module described only by a Maven POM passes nothing on to its consumers' compile classpaths, since a POM
 *   cannot say which of its dependencies belong to its API; its runtime dependencies are unchanged;</li>
 *   <li>every source set's compile classpath takes its versions from the same source set's runtime classpath, so the
 *   compiler never sees a different version of a module than the program runs with; and</li>
 *   <li>the {@code strictDependencies} extension lets one source set inherit another's declarations and output;</li>
 *   <li>the Java layout compiles an optional API before the implementation and compiles each phase with its
 *   generated sources.</li>
 * </ul>
 */
public final class StrictDependenciesPlugin implements Plugin<Project> {
    /**
     * Name of the build-script extension that declares source-set inheritance.
     */
    private static final String EXTENSION_NAME = "strictDependencies";

    /**
     * Creates a stateless plugin instance for Gradle's plugin service.
     */
    public StrictDependenciesPlugin() {
        // Gradle owns plugin construction; all configured state belongs to the target project.
    }

    /**
     * Installs the convention when Gradle's Java source-set model becomes available.
     *
     * @param project project receiving the convention
     */
    @Override
    public void apply(final Project project) {
        project.getPluginManager().withPlugin("java-base", appliedPlugin -> configure(project));
    }

    /**
     * Registers the POM rule, version consistency for every source set and the inheritance extension.
     *
     * @param project project whose source sets are configured
     */
    private static void configure(final Project project) {
        project.getDependencies().getComponents().all(PomCompileScopeRule.class);

        final SourceSetContainer sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        final ConfigurationContainer configurations = project.getConfigurations();
        sourceSets.configureEach(sourceSet -> alignCompileWithRuntime(configurations, sourceSet));

        final StrictDependenciesExtension extension = project.getExtensions().create(
            EXTENSION_NAME, StrictDependenciesExtension.class, sourceSets, configurations, project.getObjects()
        );
        project.getPluginManager().withPlugin(
            "java", appliedPlugin -> JavaSourceLayout.configure(project, sourceSets, extension)
        );
        project.afterEvaluate(evaluated -> extension.validate());
    }

    /**
     * Makes a source set's compile classpath resolve each module at the version its runtime classpath selects.
     *
     * @param configurations the project's configurations
     * @param sourceSet source set whose classpaths are aligned
     */
    private static void alignCompileWithRuntime(
        final ConfigurationContainer configurations, final SourceSet sourceSet
    ) {
        configurations.getByName(sourceSet.getCompileClasspathConfigurationName()).shouldResolveConsistentlyWith(
            configurations.getByName(sourceSet.getRuntimeClasspathConfigurationName())
        );
    }
}
