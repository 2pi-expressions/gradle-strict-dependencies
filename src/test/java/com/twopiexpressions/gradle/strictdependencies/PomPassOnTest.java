// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static com.twopiexpressions.gradle.strictdependencies.FixtureBuild.outcome;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A module described only by a Maven POM passes nothing on to compilation, while its dependencies still run.
 */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "Fixture files are written with LF line endings on every platform; javac and Gradle accept them."
)
final class PomPassOnTest {
    /**
     * Compilation of source that names a type from the POM module's dependency.
     */
    private static final String NAMES_INDIRECT = ":compileNamesIndirectJava";

    /**
     * Compilation of source that calls a method a POM module's class inherits from its dependency.
     */
    private static final String PEEKS = ":compilePeeksThroughSupertypeJava";

    /**
     * Directory holding both modes of the case.
     */
    @TempDir
    private Path directory;

    /**
     * Creates the fixture for JUnit.
     */
    PomPassOnTest() {
    }

    @Test
    void keepsPomDependenciesOffTheCompileClasspathButNotTheRuntime() throws IOException {
        final LinkedHashMap<Boolean, BuildResult> results = new LinkedHashMap<>();
        for (final FixtureBuild build : FixtureBuild.bothModes(directory)) {
            write(build);
            results.put(
                build.strict(),
                build.run(
                    NAMES_INDIRECT,
                    ":compileNamesDirectJava",
                    PEEKS,
                    ":compileDeclaresPeekJava",
                    ":runDirect"
                )
            );
        }
        final BuildResult plain = results.get(false);
        final BuildResult strict = results.get(true);

        for (
            final String task : List.of(NAMES_INDIRECT, ":compileNamesDirectJava", PEEKS, ":compileDeclaresPeekJava")
        ) {
            assertEquals(TaskOutcome.SUCCESS, outcome(plain, task), "without the plugin " + task + " compiles");
        }
        assertEquals(TaskOutcome.FAILED, outcome(strict, NAMES_INDIRECT), "naming a POM dependency's type fails");
        assertTrue(
            strict.getOutput().contains("package fixture.base does not exist"),
            "javac reports the undeclared package"
        );
        assertEquals(
            TaskOutcome.SUCCESS, outcome(strict, ":compileNamesDirectJava"), "naming only the declared module compiles"
        );
        assertEquals(TaskOutcome.FAILED, outcome(strict, PEEKS), "javac cannot read an undeclared supertype");
        assertTrue(
            strict.getOutput().contains("class file for fixture.base.Base not found"),
            "javac names the class it needs, which the consumer then declares"
        );
        assertEquals(
            TaskOutcome.SUCCESS,
            outcome(strict, ":compileDeclaresPeekJava"),
            "declaring the supertype's module directly lets javac read it"
        );
        assertNotEquals(
            outcome(plain, NAMES_INDIRECT), outcome(strict, NAMES_INDIRECT), "the plugin decides this case"
        );
        assertNotEquals(outcome(plain, PEEKS), outcome(strict, PEEKS), "the plugin decides this case");

        for (final BuildResult result : results.values()) {
            assertEquals(TaskOutcome.SUCCESS, outcome(result, ":runDirect"), "the declared module runs");
            assertTrue(
                result.getOutput().contains(FixtureModules.BASE_NAME),
                "the POM module's own dependency is on the runtime classpath"
            );
        }
    }

    /**
     * Writes a build whose source sets each declare one POM module and name either it or its dependency.
     *
     * @param build build to write
     *
     * @throws IOException when the build cannot be written
     */
    private static void write(final FixtureBuild build) throws IOException {
        final LocalRepository repository = new LocalRepository(build.root());
        FixtureModules.publishBase(repository);
        repository.pomModule(
            "fixture:lib:1.0",
            List.of(FixtureModules.BASE),
            Map.of(
                "fixture/lib/Lib.java",
                    """
                package fixture.lib;

                public final class Lib {
                    private Lib() {
                    }

                    public static String value() {
                        return new fixture.base.Base().name();
                    }
                }
                """
            )
        );
        repository.pomModule(
            "fixture:wrapper:1.0",
            List.of(FixtureModules.BASE),
            Map.of(
                "fixture/wrapper/Middle.java",
                    """
                package fixture.wrapper;

                public class Middle extends fixture.base.Base {
                }
                """
            )
        );
        build.write("settings.gradle.kts", "rootProject.name = \"pom-pass-on\"\n");
        build.write(
            "build.gradle.kts",
            """
            plugins {
                java
                %s
            }

            %s

            val namesIndirect = sourceSets.create("namesIndirect")
            val namesDirect = sourceSets.create("namesDirect")
            val peeksThroughSupertype = sourceSets.create("peeksThroughSupertype")
            val declaresPeek = sourceSets.create("declaresPeek")

            dependencies {
                "namesIndirectImplementation"("fixture:lib:1.0")
                "namesDirectImplementation"("fixture:lib:1.0")
                "peeksThroughSupertypeImplementation"("fixture:wrapper:1.0")
                "declaresPeekImplementation"("fixture:wrapper:1.0")
                "declaresPeekImplementation"("%s")
            }

            tasks.register<JavaExec>("runDirect") {
                classpath = namesDirect.runtimeClasspath
                mainClass.set("fixture.app.Direct")
            }
            """.formatted(build.pluginRequest(), FixtureModules.REPOSITORY, FixtureModules.BASE)
        );
        build.write(
            "src/namesIndirect/java/fixture/app/Indirect.java",
            """
            package fixture.app;

            import fixture.base.Base;

            public final class Indirect {
                public String value() {
                    return new Base().name();
                }
            }
            """
        );
        build.write(
            "src/namesDirect/java/fixture/app/Direct.java",
            """
            package fixture.app;

            import fixture.lib.Lib;

            public final class Direct {
                private Direct() {
                }

                public static void main(String[] arguments) {
                    System.out.println(Lib.value());
                }
            }
            """
        );
        final String peek = """
            package fixture.app;

            import fixture.wrapper.Middle;

            public final class Peek {
                public String value() {
                    return new Middle().name();
                }
            }
            """;
        build.write("src/peeksThroughSupertype/java/fixture/app/Peek.java", peek);
        build.write("src/declaresPeek/java/fixture/app/Peek.java", peek);
    }
}
