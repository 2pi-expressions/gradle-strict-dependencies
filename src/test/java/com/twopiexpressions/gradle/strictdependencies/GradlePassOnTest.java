// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static com.twopiexpressions.gradle.strictdependencies.FixtureBuild.outcome;
import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What a project's {@code api} or a module's Gradle metadata passes on reaches compilation exactly as without the
 * plugin.
 */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "Fixture files are written with LF line endings on every platform; javac and Gradle accept them."
)
final class GradlePassOnTest {
    /**
     * Directory holding both modes of the case.
     */
    @TempDir
    private Path directory;

    /**
     * Creates the fixture for JUnit.
     */
    GradlePassOnTest() {
    }

    @Test
    void keepsWhatProjectsAndGradleModulesPassOn() throws IOException {
        for (final FixtureBuild build : FixtureBuild.bothModes(directory)) {
            write(build);
            final BuildResult result = build.run(":app:compileJava", ":app:compileHiddenJava");
            assertEquals(
                TaskOutcome.SUCCESS,
                outcome(result, ":app:compileJava"),
                () -> build + ", source names types that its declarations pass on:\n" + result.getOutput()
            );
            assertEquals(
                TaskOutcome.FAILED,
                outcome(result, ":app:compileHiddenJava"),
                build + ", a project's implementation dependency stays hidden, as Gradle already keeps it"
            );
        }
    }

    /**
     * Writes a build in which one project passes on another through {@code api} and a Gradle-described module passes
     * on a POM module, and the application names types from both.
     *
     * @param build build to write
     *
     * @throws IOException when the build cannot be written
     */
    private static void write(final FixtureBuild build) throws IOException {
        final LocalRepository repository = new LocalRepository(build.root());
        FixtureModules.publishBase(repository);
        repository.gradleModule(
            "fixture:shapes:1.0",
            List.of(FixtureModules.BASE),
            Map.of(
                "fixture/shapes/Shape.java",
                    """
                package fixture.shapes;

                public class Shape extends fixture.base.Base {
                }
                """
            )
        );
        build.write(
            "settings.gradle.kts",
            "rootProject.name = \"gradle-pass-on\"\ninclude(\"leaf\", \"hidden\", \"middle\", \"app\")\n"
        );
        build.write(
            "build.gradle.kts",
            """
            plugins {
                %s
            }

            subprojects {
                apply(plugin = "java-library")
                %s
                %s
            }
            """.formatted(
                build.strictOnly("id(\"" + FixtureBuild.PLUGIN_ID + "\") apply false"),
                build.strictOnly("apply(plugin = \"" + FixtureBuild.PLUGIN_ID + "\")"),
                FixtureModules.REPOSITORY.replace("uri(\"repo\")", "uri(rootDir.resolve(\"repo\"))")
            )
        );
        build.write(
            "leaf/src/main/java/fixture/leaf/Leaf.java",
            """
            package fixture.leaf;

            public class Leaf {
                public String leafName() {
                    return "leaf";
                }
            }
            """
        );
        build.write(
            "hidden/src/main/java/fixture/hidden/Hidden.java",
            "package fixture.hidden;\n\npublic final class Hidden {\n}\n"
        );
        build.write(
            "middle/build.gradle.kts",
            "dependencies {\n    api(project(\":leaf\"))\n    implementation(project(\":hidden\"))\n}\n"
        );
        build.write(
            "middle/src/main/java/fixture/middle/Middle.java",
            "package fixture.middle;\n\npublic class Middle extends fixture.leaf.Leaf {\n}\n"
        );
        build.write(
            "app/build.gradle.kts",
            """
            sourceSets.create("hidden")

            dependencies {
                implementation(project(":middle"))
                implementation("fixture:shapes:1.0")
                "hiddenImplementation"(project(":middle"))
            }
            """
        );
        build.write(
            "app/src/main/java/fixture/app/App.java",
            """
            package fixture.app;

            import fixture.base.Base;
            import fixture.leaf.Leaf;
            import fixture.middle.Middle;
            import fixture.shapes.Shape;

            public final class App {
                public String value() {
                    final Leaf leaf = new Middle();
                    final Base base = new Shape();
                    return leaf.leafName() + base.name();
                }
            }
            """
        );
        build.write(
            "app/src/hidden/java/fixture/app/UsesHidden.java",
            """
            package fixture.app;

            public final class UsesHidden {
                private final fixture.hidden.Hidden hidden = null;
            }
            """
        );
    }
}
