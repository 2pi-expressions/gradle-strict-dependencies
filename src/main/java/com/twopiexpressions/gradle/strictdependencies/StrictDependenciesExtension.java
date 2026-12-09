// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import com.twopiexpressions.humanizer.java.annotations.PackageAccess;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import org.gradle.api.Action;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.ConfigurationContainer;
import org.gradle.api.file.FileCollection;
import org.gradle.api.model.ObjectFactory;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;

/**
 * Declares which source sets inherit another source set's dependencies and output.
 *
 * <p>Gradle's Java plugin makes {@code test} inherit {@code main}; nothing does the same for another test source set
 * or JVM test suite. In the build script,</p>
 *
 * <pre>{@code
 * strictDependencies {
 *     sourceSet("integrationTest") { inherits("test") }
 * }
 * }</pre>
 *
 * <p>gives {@code integrationTest} what {@code test} has, as {@code test} has what {@code main} has: the inherited
 * source set's {@code implementation} and {@code runtimeOnly} declarations, and its compiled output together with the
 * output it inherits in turn, and every inherited source set's {@code compileOnlyApi}. Like Gradle's own relation,
 * {@code compileOnly} declarations, annotation processors and classpath changes made directly on a source set are not
 * inherited. Source
 * sets may be named before they are created; a name that no source set has by the end of the project's evaluation,
 * or an inheritance cycle, fails the build.</p>
 */
public class StrictDependenciesExtension {
    /**
     * The project's source sets.
     */
    private final SourceSetContainer sourceSets;

    /**
     * The project's configurations.
     */
    private final ConfigurationContainer configurations;

    /**
     * Creates the lazily evaluated output collections.
     */
    private final ObjectFactory objects;

    /**
     * Which source sets inherit which, including Gradle's own {@code test} to {@code main} relation.
     */
    private final InheritanceGraph inherited = new InheritanceGraph();

    /**
     * Source sets created so far, by name. Wiring reads this map rather than the container, because Gradle forbids
     * container queries that could create elements while the container is notifying its listeners.
     */
    private final LinkedHashMap<String, SourceSet> created = new LinkedHashMap<>();

    /**
     * Inheritances already wired, as child and parent names, including the one Gradle wires itself.
     */
    private final Set<List<String>> wired = new HashSet<>();

    /**
     * Creates the extension for one project.
     *
     * @param sourceSets the project's source sets
     * @param configurations the project's configurations
     * @param objects factory for lazily evaluated file collections
     */
    @SuppressFBWarnings(
        value = "EI_EXPOSE_REP2",
        justification = "Gradle's project services are shared by design; the extension configures them."
    )
    public StrictDependenciesExtension(
        final SourceSetContainer sourceSets,
        final ConfigurationContainer configurations,
        final ObjectFactory objects
    ) {
        this.sourceSets = sourceSets;
        this.configurations = configurations;
        this.objects = objects;
        sourceSets.configureEach(sourceSet -> {
            created.put(sourceSet.getName(), sourceSet);
            wireAvailable();
        });
    }

    /**
     * Configures what one source set inherits.
     *
     * @param name name of the inheriting source set
     * @param configuration declares the inherited source sets
     */
    public void sourceSet(final String name, final Action<? super SourceSetInheritance> configuration) {
        InheritanceGraph.requireName(name);
        configuration.execute(new SourceSetInheritance(name, this));
    }

    /**
     * Makes one source set inherit another, once the two exist.
     *
     * @param child name of the inheriting source set
     * @param parent name of the inherited source set
     */
    @PackageAccess(reason = "SourceSetInheritance records the relations that its block declares.")
    void inherit(final String child, final String parent) {
        if (inherited.add(child, parent)) wireAvailable();
    }

    /**
     * Records the relation that Gradle's Java plugin already wires, so that inheriting {@code test} also inherits
     * {@code main}'s output.
     */
    @PackageAccess(reason = "The plugin records Gradle's own relation once the Java plugin is applied.")
    void recordGradleTestInheritance() {
        wired.add(List.of(SourceSet.TEST_SOURCE_SET_NAME, SourceSet.MAIN_SOURCE_SET_NAME));
        inherited.add(SourceSet.TEST_SOURCE_SET_NAME, SourceSet.MAIN_SOURCE_SET_NAME);
    }

    /**
     * Fails the build when an inheritance names a source set that the project never created.
     */
    @PackageAccess(reason = "The plugin validates the relation once the project is evaluated.")
    void validate() {
        inherited.requireAllIn(sourceSets.getNames());
    }

    /**
     * Wires every recorded inheritance whose two source sets now exist and that is not wired yet.
     */
    private void wireAvailable() {
        inherited.forEach((child, parent) -> {
            final SourceSet childSet = created.get(child);
            final SourceSet parentSet = created.get(parent);
            if (childSet != null && parentSet != null && wired.add(List.of(child, parent))) {
                wire(childSet, parentSet);
            }
        });
    }

    /**
     * Gives the inheriting source set the inherited one's declarations and output.
     *
     * @param child inheriting source set
     * @param parent inherited source set
     */
    private void wire(final SourceSet child, final SourceSet parent) {
        extend(child.getImplementationConfigurationName(), parent.getImplementationConfigurationName());
        extend(child.getRuntimeOnlyConfigurationName(), parent.getRuntimeOnlyConfigurationName());
        final String parentName = parent.getName();
        // Gradle lets test compile against main's compileOnlyApi, which main publishes for compiling its consumers.
        // A source set that inherits test, or any source set with a compileOnlyApi, sees it the same way.
        final Configuration childCompileOnly = configurations.getByName(
            child.getCompileOnlyConfigurationName()
        );
        configurations.matching(
            candidate -> inherited.withAncestors(parentName).stream().anyMatch(
                ancestor -> candidate.getName().equals(compileOnlyApiName(ancestor))
            )
        ).configureEach(childCompileOnly::extendsFrom);
        final FileCollection outputs = objects.fileCollection().from(
            (Callable<List<FileCollection>>) () -> outputsInheritedThrough(parentName)
        );
        child.setCompileClasspath(child.getCompileClasspath().plus(outputs));
        child.setRuntimeClasspath(child.getRuntimeClasspath().plus(outputs));
    }

    /**
     * Returns the name of a source set's {@code compileOnlyApi} bucket, which exists only when a plugin creates it.
     *
     * @param sourceSetName source-set name
     *
     * @return the bucket's name
     */
    private static String compileOnlyApiName(final String sourceSetName) {
        return (
            SourceSet.MAIN_SOURCE_SET_NAME.equals(sourceSetName)
            ? "compileOnlyApi"
            : sourceSetName + "CompileOnlyApi"
        );
    }

    /**
     * Makes one configuration extend another.
     *
     * @param child name of the extending configuration
     * @param parent name of the extended configuration
     */
    private void extend(final String child, final String parent) {
        configurations.getByName(child).extendsFrom(configurations.getByName(parent));
    }

    /**
     * Returns the output of a source set and of every source set it inherits.
     *
     * @param name name of the first source set
     *
     * @return the compiled outputs, nearest first
     */
    private List<FileCollection> outputsInheritedThrough(final String name) {
        final List<FileCollection> outputs = new ArrayList<>();
        for (final String member : inherited.withAncestors(name)) {
            outputs.add(Objects.requireNonNull(created.get(member), member).getOutput());
        }
        return outputs;
    }
}
