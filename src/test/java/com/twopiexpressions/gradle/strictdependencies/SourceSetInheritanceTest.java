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
 * A custom source set and a JVM test suite inherit another source set's declarations and output when told to.
 */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "Fixture files are written with LF line endings on every platform; javac and Gradle accept them."
)
final class SourceSetInheritanceTest {
    /**
     * Line printed by the integration source set, showing that main, test support and a test dependency all ran.
     */
    private static final String INHERITED = "main," + FixtureModules.BASE_NAME + "," + FixtureModules.BASE_NAME;

    /**
     * Version of the stand-in JUnit modules published to the fixture repository.
     */
    private static final String JUNIT_VERSION = "5.99.0";

    /**
     * Task that runs the integration source set.
     */
    private static final String RUN_INTEGRATION = ":runIntegration";

    /**
     * Directory holding the builds of each case.
     */
    @TempDir
    private Path directory;

    /**
     * Creates the fixture for JUnit.
     */
    SourceSetInheritanceTest() {
    }

    @Test
    void inheritsDeclarationsAndOutputThroughTestToMain() throws IOException {
        for (final FixtureBuild build : FixtureBuild.bothModes(directory)) {
            write(build, inheritance(build));
            final BuildResult result = build.run(":compileSystemTestJava", RUN_INTEGRATION);
            final TaskOutcome expected = build.strict() ? TaskOutcome.SUCCESS : TaskOutcome.FAILED;
            assertEquals(
                expected,
                outcome(result, ":compileSystemTestJava"),
                () -> build + ", the JVM test suite sees what it inherits only when told to:\n" + result.getOutput()
            );
            if (build.strict()) {
                assertEquals(
                    TaskOutcome.SUCCESS, outcome(result, RUN_INTEGRATION), "the integration source set runs"
                );
                assertTrue(
                    result.getOutput().contains(INHERITED),
                    "the integration source set runs main, test support and the test's own dependency"
                );
            } else {
                assertTrue(
                    result.getOutput().contains("package fixture.support does not exist"),
                    "without inheritance a suite cannot see test support"
                );
            }
        }
    }

    @Test
    void compilesAgainstMainsCompileOnlyApiThroughTest() throws IOException {
        final FixtureBuild build = FixtureBuild.withPlugin(directory.resolve("compile-only-api"));
        FixtureModules.publishBase(new LocalRepository(build.root()));
        build.write("settings.gradle.kts", "rootProject.name = \"compile-only-api\"\n");
        build.write(
            "build.gradle.kts",
            """
            plugins {
                `java-library`
                id("%s")
            }

            %s

            val integrationTest = sourceSets.create("integrationTest")

            dependencies {
                compileOnlyApi("%s")
            }

            strictDependencies {
                sourceSet("integrationTest") { inherits("test") }
            }
            """.formatted(FixtureBuild.PLUGIN_ID, FixtureModules.REPOSITORY, FixtureModules.BASE)
        );
        final String namesBase = """
            package fixture.it;

            public final class UsesBase {
                private final fixture.base.Base base = null;
            }
            """;
        build.write("src/test/java/fixture/it/UsesBase.java", namesBase);
        build.write("src/integrationTest/java/fixture/it/UsesBase.java", namesBase);

        final BuildResult result = build.run(":compileTestJava", ":compileIntegrationTestJava");

        assertEquals(TaskOutcome.SUCCESS, outcome(result, ":compileTestJava"), "Gradle's test sees compileOnlyApi");
        assertEquals(
            TaskOutcome.SUCCESS,
            outcome(result, ":compileIntegrationTestJava"),
            () -> "a source set inheriting test sees it too:\n" + result.getOutput()
        );
    }

    @Test
    void reusesTheConfigurationCache() throws IOException {
        final FixtureBuild build = FixtureBuild.withPlugin(directory);
        write(build, inheritance(build));
        final BuildResult first = build.run(RUN_INTEGRATION, "--configuration-cache");
        final BuildResult second = build.run(RUN_INTEGRATION, "--configuration-cache");
        assertEquals(TaskOutcome.SUCCESS, outcome(first, RUN_INTEGRATION), first::getOutput);
        assertTrue(second.getOutput().contains("Reusing configuration cache."), second::getOutput);
        assertTrue(second.getOutput().contains(INHERITED), "the reused configuration keeps the inherited classpath");
    }

    @Test
    void rejectsCyclesAndUnknownSourceSets() throws IOException {
        final FixtureBuild cyclic = FixtureBuild.withPlugin(directory.resolve("cycle"));
        write(
            cyclic,
            """
            strictDependencies {
                sourceSet("integrationTest") { inherits("test") }
                sourceSet("test") { inherits("integrationTest") }
            }
            """
        );
        final BuildResult cycle = cyclic.run("help");
        assertTrue(
            cycle.getOutput().contains("source set 'test' cannot inherit 'integrationTest'"),
            () -> "an inheritance cycle fails the build:\n" + cycle.getOutput()
        );

        final FixtureBuild misnamed = FixtureBuild.withPlugin(directory.resolve("unknown"));
        write(misnamed, "strictDependencies {\n    sourceSet(\"integrationTest\") { inherits(\"tset\") }\n}\n");
        final BuildResult unknown = misnamed.run("help");
        assertTrue(
            unknown.getOutput().contains("no source set is named 'tset'"),
            () -> "a misspelt source set fails the build:\n" + unknown.getOutput()
        );
    }

    /**
     * Returns the inheritance block used by the plugin's mode of the main case.
     *
     * @param build build being written
     *
     * @return the block, or nothing without the plugin
     */
    private static String inheritance(final FixtureBuild build) {
        return build.strictOnly(
            """
            strictDependencies {
                sourceSet("integrationTest") { inherits("test") }
                sourceSet("systemTest") { inherits("integrationTest") }
            }
            """
        );
    }

    /**
     * Writes a build with a test support class, an integration source set and a JVM test suite.
     *
     * @param build build to write
     * @param inheritance the build script's inheritance block
     *
     * @throws IOException when the build cannot be written
     */
    private static void write(final FixtureBuild build, final String inheritance) throws IOException {
        final LocalRepository repository = new LocalRepository(build.root());
        FixtureModules.publishBase(repository);
        repository.pomModule(
            "org.junit.jupiter:junit-jupiter:" + JUNIT_VERSION,
            List.of(),
            Map.of("fixture/junit/StandIn.java", "package fixture.junit;\n\npublic final class StandIn {\n}\n")
        );
        repository.pomModule(
            "org.junit.platform:junit-platform-launcher:1.99.0",
            List.of(),
            Map.of("fixture/launcher/StandIn.java", "package fixture.launcher;\n\npublic final class StandIn {\n}\n")
        );
        build.write("settings.gradle.kts", "rootProject.name = \"source-set-inheritance\"\n");
        build.write(
            "build.gradle.kts",
            """
            plugins {
                java
                %s
            }

            %s

            val integrationTest = sourceSets.create("integrationTest")

            testing {
                suites {
                    register<JvmTestSuite>("systemTest") {
                        useJUnitJupiter("%s")
                    }
                }
            }

            dependencies {
                testImplementation("%s")
                constraints {
                    "systemTestRuntimeOnly"("org.junit.platform:junit-platform-launcher:1.99.0")
                }
            }

            %s

            tasks.register<JavaExec>("runIntegration") {
                classpath = integrationTest.runtimeClasspath
                mainClass.set("fixture.it.Check")
            }
            """.formatted(
                build.pluginRequest(), FixtureModules.REPOSITORY, JUNIT_VERSION, FixtureModules.BASE, inheritance
            )
        );
        build.write(
            "src/main/java/fixture/app/App.java",
            """
            package fixture.app;

            public final class App {
                private App() {
                }

                public static String name() {
                    return "main";
                }
            }
            """
        );
        build.write(
            "src/test/java/fixture/support/Support.java",
            """
            package fixture.support;

            public final class Support {
                private Support() {
                }

                public static String name() {
                    return new fixture.base.Base().name();
                }
            }
            """
        );
        build.write(
            "src/integrationTest/java/fixture/it/Check.java",
            """
            package fixture.it;

            import fixture.app.App;
            import fixture.base.Base;
            import fixture.support.Support;

            public final class Check {
                private Check() {
                }

                public static void main(String[] arguments) {
                    System.out.println(App.name() + "," + Support.name() + "," + new Base().name());
                }
            }
            """
        );
        build.write(
            "src/systemTest/java/fixture/st/SystemCheck.java",
            """
            package fixture.st;

            import fixture.app.App;
            import fixture.it.Check;
            import fixture.support.Support;

            public final class SystemCheck {
                public String value() {
                    Check.main(new String[0]);
                    return App.name() + Support.name();
                }
            }
            """
        );
    }
}
