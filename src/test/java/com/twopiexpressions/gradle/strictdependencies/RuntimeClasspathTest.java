// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The plugin narrows only what compiles: the runtime classpath is the one the build resolves without it. That holds
 * when the build excludes a module from one dependency while another dependency still brings it, excludes a module
 * from a whole configuration, or forces a version, which is how builds commonly settle version conflicts.
 */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "Fixture files are written with LF line endings on every platform; javac and Gradle accept them."
)
final class RuntimeClasspathTest {
    /**
     * Prefix of the line in which the fixture reports its runtime modules.
     */
    private static final String RUNTIME = "runtime=";

    /**
     * Prefix of the line in which the fixture reports compile modules resolved to another version than at runtime.
     */
    private static final String MISMATCH = "version-mismatch=";

    /**
     * The module that two dependencies bring at different versions.
     */
    private static final String LEAF = "fixture:leaf:";

    /**
     * The module whose version the build forces.
     */
    private static final String PINNED = "fixture:pinned:";

    /**
     * Directory holding both modes of the case.
     */
    @TempDir
    private Path directory;

    /**
     * Creates the fixture for JUnit.
     */
    RuntimeClasspathTest() {
    }

    @Test
    void leavesTheRuntimeClasspathAsTheBuildResolvesIt() throws IOException {
        final List<String> runtimes = new ArrayList<>();
        for (final FixtureBuild build : FixtureBuild.bothModes(directory)) {
            write(build);
            final BuildResult result = build.run(":compileJava", ":resolvedModules");
            assertEquals(
                TaskOutcome.SUCCESS,
                FixtureBuild.outcome(result, ":compileJava"),
                () -> build + " compiles a declared input excluded at runtime"
            );
            runtimes.add(reported(result, RUNTIME, build));
            assertEquals(
                MISMATCH + "[]", reported(result, MISMATCH, build), () -> build + " compiles with the runtime versions"
            );
        }
        assertEquals(
            RUNTIME + "[fixture:dropped:1.0, fixture:facade:1.0, fixture:leaf:1.0, fixture:other:1.0,"
            + " fixture:pinned:1.0]",

            runtimes.get(0),
            "the exclusions and the forced version settle the runtime classpath"
        );
        assertEquals(runtimes.get(0), runtimes.get(1), "the runtime classpath does not depend on the plugin");
    }

    /**
     * Finds the fixture's report line with the given prefix.
     *
     * @param result the fixture build's result
     * @param prefix the line's prefix
     * @param build the build, for the failure message
     *
     * @return the whole line
     */
    private static String reported(final BuildResult result, final String prefix, final FixtureBuild build) {
        return result.getOutput().lines().filter(line -> line.startsWith(prefix)).findFirst().orElseThrow(
            () -> new AssertionError(build + " printed no " + prefix + " line:\n" + result.getOutput())
        );
    }

    /**
     * Gives a fixture module one empty class, in a package of its own.
     *
     * @param name the class's name, which also names its package
     *
     * @return the module's sources by path
     */
    private static Map<String, String> type(final String name) {
        final String packageName = "fixture." + name.toLowerCase(Locale.ROOT);
        return Map.of(
            packageName.replace('.', '/') + "/" + name + ".java",
                "package " + packageName + ";\n\npublic final class " + name + " {\n}\n"
        );
    }

    /**
     * Writes a build in which one module arrives through two dependencies at different versions and is excluded
     * from one of them, another is excluded from the runtime classpath only, and a third has a forced version.
     *
     * @param build build to write
     *
     * @throws IOException when the build cannot be written
     */
    private static void write(final FixtureBuild build) throws IOException {
        final LocalRepository repository = new LocalRepository(build.root());
        for (final String version : List.of("1.0", "2.0")) {
            repository.pomModule(LEAF + version, List.of(), type("Leaf"));
            repository.pomModule(PINNED + version, List.of(), type("Pinned"));
        }
        repository.pomModule("fixture:facade:1.0", List.of(LEAF + "2.0"), type("Facade"));
        repository.pomModule("fixture:other:1.0", List.of(LEAF + "1.0"), type("Other"));
        repository.pomModule("fixture:unwanted:1.0", List.of(), type("Unwanted"));
        repository.pomModule("fixture:dropped:1.0", List.of("fixture:unwanted:1.0"), type("Dropped"));
        repository.pomModule("fixture:compiler-input:1.0", List.of(), type("CompilerInput"));
        build.write("settings.gradle.kts", "rootProject.name = \"runtime-classpath\"\n");
        build.write(
            "src/main/java/example/UsesCompilerInput.java",
            """
            package example;

            import fixture.compilerinput.CompilerInput;

            class UsesCompilerInput {
                CompilerInput value;
            }
            """
        );
        build.write(
            "build.gradle.kts",
            """
            import org.gradle.api.artifacts.component.ModuleComponentIdentifier

            plugins {
                java
                %s
            }

            %s

            dependencies {
                // The leaf comes at 2.0 through the facade and at 1.0 through the other module; the exclusion keeps
                // 1.0, which the other module still brings.
                implementation("fixture:facade:1.0") {
                    exclude(group = "fixture", module = "leaf")
                }
                implementation("fixture:other:1.0")
                implementation("fixture:dropped:1.0")
                implementation("fixture:compiler-input:1.0")
                implementation("%s2.0")
            }

            configurations.runtimeClasspath {
                exclude(group = "fixture", module = "unwanted")
                exclude(group = "fixture", module = "compiler-input")
            }
            configurations.all {
                resolutionStrategy.force("%s1.0")
            }

            tasks.register("resolvedModules") {
                val compile = configurations.compileClasspath.get().incoming.resolutionResult
                val runtime = configurations.runtimeClasspath.get().incoming.resolutionResult
                doLast {
                    fun modules(result: org.gradle.api.artifacts.result.ResolutionResult) =
                        result.allComponents.mapNotNull { it.id as? ModuleComponentIdentifier }
                    val runtimeVersions = modules(runtime).associate { it.moduleIdentifier to it.version }
                    println("%s" + modules(runtime).map { it.displayName }.sorted())
                    println(
                        "%s" + modules(compile).filter {
                            runtimeVersions[it.moduleIdentifier]?.let { version -> version != it.version } ?: false
                        }.map { it.displayName }.sorted()
                    )
                }
            }
            """.formatted(build.pluginRequest(), FixtureModules.REPOSITORY, PINNED, PINNED, RUNTIME, MISMATCH)
        );
    }
}
