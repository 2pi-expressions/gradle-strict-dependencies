// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static com.twopiexpressions.gradle.strictdependencies.FixtureBuild.outcome;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Exercises separately compiled API, implementation and test source sets and their generated inputs.
 */
final class JavaSourceLayoutTest {
    /**
     * Fixture workspace.
     */
    @TempDir
    private Path directory;

    /**
     * Creates the JUnit fixture.
     */
    JavaSourceLayoutTest() {
    }

    @Test
    void compilesGeneratedFilesWithTheirPhaseAndUsesClassDirectoriesAcrossProjects() throws IOException {
        final Fixture fixture = new Fixture(FixtureBuild.withPlugin(directory));
        fixture.write();

        final BuildResult classes = fixture.build().run(":consumer:compileJava", ":library:runLayoutTest");
        assertEquals(TaskOutcome.SUCCESS, outcome(classes, ":library:compileApiJava"), classes::getOutput);
        assertEquals(TaskOutcome.SUCCESS, outcome(classes, ":consumer:compileJava"), classes::getOutput);
        assertEquals(TaskOutcome.SUCCESS, outcome(classes, ":library:runLayoutTest"), classes::getOutput);
        assertNull(classes.task(":library:jar"), "compiling against a project must not build its JAR");

        final BuildResult archive = fixture.build().run(":library:jar");
        assertEquals(TaskOutcome.SUCCESS, outcome(archive, ":library:jar"), archive::getOutput);
        try (ZipFile jar = new ZipFile(fixture.build().root().resolve("library/build/libs/library.jar").toFile())) {
            assertNotNull(jar.getEntry("layout/Surface.class"), "the archive contains API classes");
            assertNotNull(
                jar.getEntry("layout/Implementation.class"), "the archive contains implementation classes"
            );
        }

        fixture.build().write(
            "library/src/api/java/layout/Surface.java",
            "package layout; public class Surface { Implementation invalid; }"
        );
        final BuildResult backward = fixture.build().run(":library:compileApiJava");
        assertEquals(TaskOutcome.FAILED, outcome(backward, ":library:compileApiJava"), backward::getOutput);
        assertTrue(backward.getOutput().contains("cannot find symbol"), backward::getOutput);
    }

    /**
     * Local Java build with an API, generated inputs and an independent consumer.
     *
     * @param build build driven by TestKit
     */
    private record Fixture(FixtureBuild build) {
        /**
         * Writes all six source directories and the consumer.
         *
         * @throws IOException when test sources cannot be written
         */
        void write() throws IOException {
            build.write(
                "settings.gradle.kts",
                """
                rootProject.name = "layout"
                include("library", "contract", "consumer")
                """
            );
            build.write(
                "library/build.gradle.kts",
                """
                plugins {
                    `java-library`
                    PLUGIN_REQUEST
                }

                dependencies { api(project(":contract")) }

                tasks.register<JavaExec>("runLayoutTest") {
                    classpath = sourceSets.test.get().runtimeClasspath
                    mainClass = "layout.Probe"
                }
                """.replace("PLUGIN_REQUEST", build.pluginRequest())
            );
            build.write(
                "consumer/build.gradle.kts",
                """
                plugins { java }
                dependencies { implementation(project(":library")) }
                """
            );
            build.write("contract/build.gradle.kts", "plugins { `java-library` }");
            build.write("contract/src/main/java/contract/Base.java", "package contract; public class Base {}");
            writeJava(
                "api",
                "Surface",
                """
                public class Surface extends contract.Base {
                    public String label() { return ApiGeneration.value(); }
                }
                """
            );
            writeJava(
                "api-generated", "ApiGeneration", "class ApiGeneration { static String value() { return \"A\"; } }"
            );
            writeJava(
                "main",
                "Implementation",
                """
                public class Implementation extends Surface {
                    public String output() { return label() + Code.value(); }
                }
                """
            );
            writeJava("main-generated", "Code", "class Code { static String value() { return \"B\"; } }");
            writeJava(
                "test",
                "Probe",
                """
                public class Probe {
                    public static void main(String[] args) {
                        if (!Expected.value().equals(new Implementation().output())) throw new AssertionError();
                        if (!"A".equals(new Surface().label())) throw new AssertionError();
                    }
                }
                """
            );
            writeJava("test-generated", "Expected", "class Expected { static String value() { return \"AB\"; } }");
            build.write(
                "consumer/src/main/java/Client.java",
                """
                public class Client {
                    contract.Base api = new layout.Surface();
                    layout.Implementation implementation;
                }
                """
            );
        }

        /**
         * Writes a Java class in one fixture source directory.
         *
         * @param phase source directory name
         * @param name Java type name
         * @param declaration class source after its package statement
         *
         * @throws IOException when the fixture cannot be written
         */
        private void writeJava(final String phase, final String name, final String declaration) throws IOException {
            build.write("library/src/" + phase + "/java/layout/" + name + ".java", "package layout; " + declaration);
        }
    }
}
