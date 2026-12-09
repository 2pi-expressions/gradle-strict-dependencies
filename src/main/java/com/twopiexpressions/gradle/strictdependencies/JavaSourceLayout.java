// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import com.twopiexpressions.humanizer.java.annotations.PackageAccess;
import org.gradle.api.Project;
import org.gradle.api.artifacts.ConfigurationContainer;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.jvm.tasks.Jar;

/**
 * Compiles a project's API before its implementation and adds generated sources to the matching compilation.
 */
@PackageAccess(reason = "The strict-dependencies plugin installs this layout when the Java plugin is present.")
final class JavaSourceLayout {
    /**
     * Uses the class only as a namespace.
     */
    private JavaSourceLayout() {
    }

    /**
     * Connects the API, main and test source sets without creating any source directories.
     *
     * @param project Java project receiving the layout
     * @param sourceSets Gradle's source sets for that project
     * @param extension shared source-set inheritance convention
     */
    @PackageAccess(reason = "The Java plugin callback installs the source layout.")
    static void configure(
        final Project project,
        final SourceSetContainer sourceSets,
        final StrictDependenciesExtension extension
    ) {
        final SourceSet api = sourceSets.maybeCreate("api");
        final SourceSet main = sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME);
        final SourceSet test = sourceSets.getByName(SourceSet.TEST_SOURCE_SET_NAME);
        for (final SourceSet sourceSet : new SourceSet[] { api, main, test }) {
            sourceSet.getJava().srcDir("src/" + sourceSet.getName() + "-generated/java");
        }

        extension.recordGradleTestInheritance();
        extension.inherit(main.getName(), api.getName());
        test.setCompileClasspath(test.getCompileClasspath().plus(api.getOutput()));
        test.setRuntimeClasspath(test.getRuntimeClasspath().plus(api.getOutput()));

        final ConfigurationContainer configurations = project.getConfigurations();
        project.getPluginManager().withPlugin(
            "java-library",
            applied -> {
                configurations.named(api.getImplementationConfigurationName()).configure(
                    apiImplementation -> apiImplementation.extendsFrom(configurations.getByName("api"))
                );
                configurations.named(api.getCompileOnlyConfigurationName()).configure(
                    apiOnly -> apiOnly.extendsFrom(configurations.getByName("compileOnlyApi"))
                );
            }
        );
        configurations.named(test.getCompileOnlyConfigurationName()).configure(
            testOnly -> testOnly.extendsFrom(
                configurations.getByName(main.getCompileOnlyConfigurationName()),
                configurations.getByName(api.getCompileOnlyConfigurationName())
            )
        );
        configurations.named("apiElements").configure(
            exports -> exports.getOutgoing().getVariants().matching(variant -> "classes".equals(variant.getName()))
            .configureEach(classes -> {
                classes.artifact(
                    api.getJava().getDestinationDirectory(),
                    artifact -> {
                        artifact.setType("java-classes-directory");
                        artifact.builtBy(project.getTasks().named(api.getCompileJavaTaskName()));
                    }
                );
            })
        );

        project.getTasks().named("jar", Jar.class).configure(archive -> archive.from(api.getOutput()));

        project.getTasks().withType(Jar.class).matching(archive -> "sourcesJar".equals(archive.getName()))
        .configureEach(archive -> archive.from(api.getAllSource()));
    }
}
