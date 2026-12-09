// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static com.twopiexpressions.gradle.strictdependencies.FixtureBuild.outcome;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
 * The compile classpath is a subset of the runtime classpath at the same versions, except for compile-only
 * declarations.
 */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "Fixture files are written with LF line endings on every platform; javac and Gradle accept them."
)
final class VersionConsistencyTest {
    /**
     * Prefix of the line in which the fixture reports compile modules absent from the runtime classpath.
     */
    private static final String REPORT = "compile-outside-runtime=";

    /**
     * Directory holding both modes of the case.
     */
    @TempDir
    private Path directory;

    /**
     * Creates the fixture for JUnit.
     */
    VersionConsistencyTest() {
    }

    @Test
    void compilesAgainstTheVersionsItRunsWith() throws IOException {
        for (final FixtureBuild build : FixtureBuild.bothModes(directory)) {
            write(build);
            final BuildResult result = build.run(":compileJava", ":compileOutsideRuntime");
            assertEquals(
                TaskOutcome.SUCCESS,
                outcome(result, ":compileJava"),

                () -> build + ", a compile-only BOM, a later parent and a declared module compile:\n"
                + result.getOutput()
            );
            final String expected = REPORT + (
                build.strict()
                ? "[fixture:compile-api:1.0, fixture:compile-bom:1.0]"
                : "[fixture:compile-api:1.0, fixture:compile-bom:1.0, fixture:shared:1.0]"
            );
            assertTrue(
                result.getOutput().contains(expected),
                () -> build + ", expected " + expected + " in:\n" + result.getOutput()
            );
        }
    }

    /**
     * Writes a build whose runtime raises a declared module's version, with a compile-only BOM and a parent
     * configuration added after the plugin.
     *
     * @param build build to write
     *
     * @throws IOException when the build cannot be written
     */
    private static void write(final FixtureBuild build) throws IOException {
        final LocalRepository repository = new LocalRepository(build.root());
        FixtureModules.publishBase(repository);
        for (final String version : List.of("1.0", "2.0")) {
            repository.pomModule(
                "fixture:shared:" + version,
                List.of(),
                Map.of(
                    "fixture/shared/Shared.java",
                        """
                    package fixture.shared;

                    public final class Shared {
                        private Shared() {
                        }

                        public static String version() {
                            return "%s";
                        }
                    }
                    """.formatted(version)
                )
            );
        }
        repository.pomModule(
            "fixture:runner:1.0",
            List.of("fixture:shared:2.0"),
            Map.of("fixture/runner/Runner.java", "package fixture.runner;\n\npublic final class Runner {\n}\n")
        );
        repository.pomModule(
            "fixture:compile-api:1.0",
            List.of(),
            Map.of("fixture/api/CompileApi.java", "package fixture.api;\n\npublic final class CompileApi {\n}\n")
        );
        repository.bom("fixture:compile-bom:1.0", List.of("fixture:compile-api:1.0"));
        build.write("settings.gradle.kts", "rootProject.name = \"version-consistency\"\n");
        build.write(
            "build.gradle.kts",
            """
            plugins {
                java
                %s
            }

            %s

            dependencies {
                implementation("fixture:shared:1.0")
                runtimeOnly("fixture:runner:1.0")
                compileOnly(platform("fixture:compile-bom:1.0"))
                compileOnly("fixture:compile-api")
            }

            // Added after the plugin, as a later part of a build script or another plugin would.
            val late by configurations.creating
            configurations.implementation { extendsFrom(late) }
            dependencies { late("%s") }

            tasks.register("compileOutsideRuntime") {
                val compile = configurations.compileClasspath.get().incoming.resolutionResult
                val runtime = configurations.runtimeClasspath.get().incoming.resolutionResult
                doLast {
                    fun modules(result: org.gradle.api.artifacts.result.ResolutionResult) =
                        result.allComponents.map { it.moduleVersion.toString() }.toSet()
                    println("%s" + (modules(compile) - modules(runtime)).sorted())
                }
            }
            """.formatted(build.pluginRequest(), FixtureModules.REPOSITORY, FixtureModules.BASE, REPORT)
        );
        build.write(
            "src/main/java/fixture/app/App.java",
            """
            package fixture.app;

            import fixture.api.CompileApi;
            import fixture.base.Base;
            import fixture.shared.Shared;

            public final class App {
                private final CompileApi api = null;

                public String value() {
                    return Shared.version() + new Base().name();
                }
            }
            """
        );
    }
}
