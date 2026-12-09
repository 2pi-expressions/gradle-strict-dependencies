// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.BuildTask;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;

/**
 * Drives one disposable Gradle build, written either with the plugin applied or without it.
 *
 * <p>Each case writes the same fixture twice, once in each mode, so that it can show what the plugin changes and what
 * it leaves as Gradle has it. Builds run offline against the plugin under test and a local repository.</p>
 *
 * @param root root directory of this build
 * @param strict whether this build applies the plugin
 */
record FixtureBuild(Path root, boolean strict) {
    /**
     * Identifier under which the plugin under test is applied.
     */
    static final String PLUGIN_ID = "com.2pi-expressions.gradle.strict-dependencies";

    /**
     * Prepares the build of one case that applies the plugin.
     *
     * @param parent directory holding the case's builds
     *
     * @return the build with the plugin
     */
    static FixtureBuild withPlugin(final Path parent) {
        return new FixtureBuild(parent.resolve("strict"), /* strict= */ true);
    }

    /**
     * Prepares the build of one case that does not apply the plugin.
     *
     * @param parent directory holding the case's builds
     *
     * @return the build without the plugin
     */
    static FixtureBuild withoutPlugin(final Path parent) {
        return new FixtureBuild(parent.resolve("plain"), /* strict= */ false);
    }

    /**
     * Returns both modes of one case, without the plugin first.
     *
     * @param parent directory holding both builds
     *
     * @return the build without the plugin, then the build with it
     */
    static List<FixtureBuild> bothModes(final Path parent) {
        return List.of(withoutPlugin(parent), withPlugin(parent));
    }

    /**
     * Returns the plugin request for a {@code plugins} block, or nothing without the plugin.
     *
     * @return Kotlin DSL plugin request, or an empty line
     */
    String pluginRequest() {
        return strict ? "id(\"" + PLUGIN_ID + "\")" : "";
    }

    /**
     * Returns build-script text that only the build with the plugin contains.
     *
     * @param text text used by the plugin's own DSL
     *
     * @return the text, or nothing without the plugin
     */
    String strictOnly(final String text) {
        return strict ? text : "";
    }

    /**
     * Writes one UTF-8 file, creating its directories.
     *
     * @param relativePath path relative to the build root
     * @param content complete file content
     *
     * @throws IOException when the file cannot be written
     */
    void write(final String relativePath, final String content) throws IOException {
        final Path target = root.resolve(relativePath);
        Files.createDirectories(Objects.requireNonNull(target.getParent()));
        Files.writeString(target, content);
    }

    /**
     * Runs the build without expecting a particular outcome, so each task's outcome can be inspected.
     *
     * @param arguments task names and command-line arguments
     *
     * @return the build result
     */
    BuildResult run(final String... arguments) {
        final String[] complete = Stream.concat(
            Stream.of(arguments),
            Stream.of("--offline", "--stacktrace", "--continue")
        ).toArray(String[]::new);
        return GradleRunner.create().withProjectDir(root.toFile()).withPluginClasspath().withArguments(complete).run();
    }

    /**
     * Returns a task's outcome, failing the test when the task did not run at all.
     *
     * @param result build result
     * @param path task path
     *
     * @return the task's outcome
     */
    static TaskOutcome outcome(final BuildResult result, final String path) {
        final BuildTask task = result.task(path);
        assertNotNull(task, () -> "task " + path + " did not run:\n" + result.getOutput());
        return Objects.requireNonNull(task).getOutcome();
    }

    /**
     * Describes the mode for assertion messages.
     *
     * @return "with the plugin" or "without the plugin"
     */
    @Override
    public String toString() {
        return strict ? "with the plugin" : "without the plugin";
    }
}
