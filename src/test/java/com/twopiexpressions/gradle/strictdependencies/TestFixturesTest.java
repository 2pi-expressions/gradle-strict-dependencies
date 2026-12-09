// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static com.twopiexpressions.gradle.strictdependencies.FixtureBuild.outcome;
import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Another project's test fixtures reach a consumer's tests as they do without the plugin.
 */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "Fixture files are written with LF line endings on every platform; javac and Gradle accept them."
)
final class TestFixturesTest {
    /**
     * Compilation of tests that declare both the library and its test fixtures.
     */
    private static final String DECLARES_BOTH = ":consumer:compileTestJava";

    /**
     * Compilation of tests that declare only the test fixtures.
     */
    private static final String FIXTURES_ONLY = ":fixturesOnly:compileTestJava";

    /**
     * Directory holding both modes of the case.
     */
    @TempDir
    private Path directory;

    /**
     * Creates the fixture for JUnit.
     */
    TestFixturesTest() {
    }

    @Test
    void sharesTestFixturesAcrossProjects() throws IOException {
        final LinkedHashMap<Boolean, BuildResult> results = new LinkedHashMap<>();
        for (final FixtureBuild build : FixtureBuild.bothModes(directory)) {
            write(build);
            final BuildResult result = build.run(DECLARES_BOTH, FIXTURES_ONLY);
            results.put(build.strict(), result);
            assertEquals(
                TaskOutcome.SUCCESS,
                outcome(result, DECLARES_BOTH),
                () -> build + ", tests use another project's fixtures:\n" + result.getOutput()
            );
        }
        assertEquals(
            outcome(results.get(false), FIXTURES_ONLY),
            outcome(results.get(true), FIXTURES_ONLY),
            "declaring only the fixtures gives the same result as without the plugin"
        );
    }

    /**
     * Writes a library with test fixtures and two consumers of them.
     *
     * @param build build to write
     *
     * @throws IOException when the build cannot be written
     */
    private static void write(final FixtureBuild build) throws IOException {
        build.write(
            "settings.gradle.kts",
            "rootProject.name = \"test-fixtures\"\ninclude(\"lib\", \"consumer\", \"fixturesOnly\")\n"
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
            }
            """.formatted(
                build.strictOnly("id(\"" + FixtureBuild.PLUGIN_ID + "\") apply false"),
                build.strictOnly("apply(plugin = \"" + FixtureBuild.PLUGIN_ID + "\")")
            )
        );
        build.write("lib/build.gradle.kts", "plugins {\n    `java-test-fixtures`\n}\n");
        build.write(
            "lib/src/main/java/fixture/lib/Widget.java",
            """
            package fixture.lib;

            public class Widget {
                public String name() {
                    return "widget";
                }
            }
            """
        );
        build.write(
            "lib/src/testFixtures/java/fixture/lib/WidgetFixtures.java",
            """
            package fixture.lib;

            public final class WidgetFixtures {
                private WidgetFixtures() {
                }

                public static Widget create() {
                    return new Widget();
                }
            }
            """
        );
        build.write(
            "consumer/build.gradle.kts",
            """
            dependencies {
                testImplementation(project(":lib"))
                testImplementation(testFixtures(project(":lib")))
            }
            """
        );
        build.write(
            "fixturesOnly/build.gradle.kts",
            "dependencies {\n    testImplementation(testFixtures(project(\":lib\")))\n}\n"
        );
        final String consumer = """
            package fixture.consumer;

            import fixture.lib.WidgetFixtures;

            public final class UsesFixtures {
                public String value() {
                    return WidgetFixtures.create().name();
                }
            }
            """;
        build.write("consumer/src/test/java/fixture/consumer/UsesFixtures.java", consumer);
        build.write("fixturesOnly/src/test/java/fixture/consumer/UsesFixtures.java", consumer);
    }
}
