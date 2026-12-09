// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static com.twopiexpressions.gradle.strictdependencies.FixtureBuild.outcome;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs the README's build snippets so that the documentation and the plugin cannot drift apart.
 */
final class ReadmeSnippetTest {
    /**
     * Directory holding the snippet builds.
     */
    @TempDir
    private Path directory;

    /**
     * Creates the fixture for JUnit.
     */
    ReadmeSnippetTest() {
    }

    @Test
    void appliesTheBasicSnippet() throws IOException {
        final FixtureBuild build = FixtureBuild.withPlugin(directory);
        build.write(
            "settings.gradle.kts",
            "rootProject.name = \"readme-fixture\"\ninclude(\"api\", \"annotations\", \"runtime-provider\")\n"
        );
        build.write(
            "build.gradle.kts",
            snippet("basic-build") + """

            tasks.register<JavaExec>("runReadme") {
                classpath = sourceSets["main"].runtimeClasspath
                mainClass.set("readme.Main")
            }
            """
        );
        for (final String project : new String[] { "api", "annotations", "runtime-provider" }) {
            build.write(project + "/build.gradle.kts", "plugins { `java-library` }\n");
        }
        build.write(
            "api/src/main/java/readme/api/Greeting.java",
            """
            package readme.api;

            public final class Greeting {
                private Greeting() {
                }

                public static String text() {
                    return "api";
                }
            }
            """
        );
        build.write(
            "annotations/src/main/java/readme/annotations/Marker.java",
            """
            package readme.annotations;

            import java.lang.annotation.Retention;
            import java.lang.annotation.RetentionPolicy;

            @Retention(RetentionPolicy.CLASS)
            public @interface Marker {
            }
            """
        );
        build.write(
            "runtime-provider/src/main/java/readme/provider/Provider.java",
            """
            package readme.provider;

            public final class Provider {
                private Provider() {
                }

                public static String text() {
                    return "provider";
                }
            }
            """
        );
        build.write(
            "src/main/java/readme/Main.java",
            """
            package readme;

            import readme.annotations.Marker;
            import readme.api.Greeting;

            @Marker
            public final class Main {
                private Main() {
                }

                public static void main(String[] arguments) throws ReflectiveOperationException {
                    final Object provider = Class.forName("readme.provider.Provider").getMethod("text").invoke(null);
                    System.out.println(Greeting.text() + "+" + provider);
                }
            }
            """
        );

        final BuildResult result = build.run("runReadme");

        assertEquals(TaskOutcome.SUCCESS, outcome(result, ":runReadme"), result::getOutput);
        assertTrue(
            result.getOutput().contains("api+provider"),
            "the declared API compiles and the runtime-only provider runs"
        );
    }

    @Test
    void appliesTheInheritanceSnippet() throws IOException {
        final FixtureBuild build = FixtureBuild.withPlugin(directory);
        build.write("settings.gradle.kts", "rootProject.name = \"readme-inheritance\"\n");
        build.write("build.gradle.kts", snippet("inheritance-build"));
        build.write("src/test/java/fixture/Support.java", "package fixture;\n\npublic final class Support {\n}\n");
        build.write(
            "src/integrationTest/java/fixture/UsesSupport.java",
            "package fixture;\n\npublic final class UsesSupport {\n    private final Support support = null;\n}\n"
        );
        final BuildResult result = build.run("compileIntegrationTestJava");
        assertEquals(
            TaskOutcome.SUCCESS, outcome(result, ":compileIntegrationTestJava"), result::getOutput
        );
    }

    /**
     * Extracts the Kotlin body of one marked fenced block of the README.
     *
     * @param name snippet name used in its markers
     *
     * @return the build script without fence lines
     *
     * @throws IOException when the README cannot be read
     */
    private static String snippet(final String name) throws IOException {
        final Path projectRoot = Path.of(
            Objects.requireNonNull(
                System.getProperty("twopi.strictDependencies.projectDir"),
                "The build must identify the gradle-strict-dependencies project root."
            )
        );
        final String readme = Files.readString(projectRoot.resolve("README.md"));
        final String start = "<!-- tested-snippet:" + name + ":start -->";
        final String end = "<!-- tested-snippet:" + name + ":end -->";
        final int markedStart = readme.indexOf(start);
        final int markedEnd = readme.indexOf(end, markedStart + start.length());
        assertTrue(markedStart >= 0 && markedEnd > markedStart, "The README keeps the markers of snippet " + name);
        final String marked = readme.substring(markedStart + start.length(), markedEnd);
        final String fence = "```kotlin\n";
        final int bodyStart = marked.indexOf(fence);
        final int bodyEnd = marked.lastIndexOf("```");
        assertTrue(bodyStart >= 0 && bodyEnd > bodyStart, "Snippet " + name + " is one Kotlin fenced block");
        return marked.substring(bodyStart + fence.length(), bodyEnd);
    }
}
