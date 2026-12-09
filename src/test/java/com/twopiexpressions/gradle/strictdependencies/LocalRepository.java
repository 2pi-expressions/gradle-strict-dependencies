// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Publishes compiled fixture modules into a local Maven repository, described by a POM alone or also by Gradle
 * module metadata.
 *
 * <p>A module's classes compile against every JAR already in the repository, so modules are published in dependency
 * order. A dependency is given as {@code group:name:version}.</p>
 */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "Fixture files are written with LF line endings on every platform; javac and Gradle accept them."
)
final class LocalRepository {
    /**
     * Marker by which a POM tells Gradle that Gradle module metadata sits beside it.
     */
    private static final String GRADLE_METADATA_MARKER = "<!-- do_not_remove: published-with-gradle-metadata -->";

    /**
     * Repository root.
     */
    private final Path root;

    /**
     * Directory in which fixture sources are compiled.
     */
    private final Path work;

    /**
     * Creates a repository under a build's root directory.
     *
     * @param buildRoot root of the build that reads the repository from {@code repo}
     */
    LocalRepository(final Path buildRoot) {
        this.root = buildRoot.resolve("repo");
        this.work = buildRoot.resolve("fixture-work");
    }

    /**
     * Publishes a module described only by a POM, whose dependencies are in the compile scope.
     *
     * @param coordinates module coordinates
     * @param dependencies coordinates of its compile-scope dependencies
     * @param sources Java sources keyed by their path below the source root
     *
     * @throws IOException when the module cannot be written
     */
    void pomModule(final String coordinates, final List<String> dependencies, final Map<String, String> sources)
    throws IOException {
        final Module module = Module.parse(coordinates);
        writeJar(module, sources);
        writePom(module, dependencies, "");
    }

    /**
     * Publishes a module described by Gradle module metadata that passes its dependencies on as its API, with the
     * POM that Gradle would publish beside it.
     *
     * @param coordinates module coordinates
     * @param apiDependencies coordinates of the dependencies it passes on
     * @param sources Java sources keyed by their path below the source root
     *
     * @throws IOException when the module cannot be written
     */
    void gradleModule(final String coordinates, final List<String> apiDependencies, final Map<String, String> sources)
    throws IOException {
        final Module module = Module.parse(coordinates);
        writeJar(module, sources);
        writePom(module, apiDependencies, GRADLE_METADATA_MARKER);
        final String dependencies = apiDependencies.stream().map(Module::parse).map(
            dependency -> """
                {"group":"%s","module":"%s","version":{"requires":"%s"}}""".formatted(
                    dependency.group(), dependency.name(), dependency.version()
                )
        ).collect(Collectors.joining(","));
        final String file = """
            {"name":"%1$s","url":"%1$s"}""".formatted(module.fileName("jar"));
        Files.writeString(
            module.directory(root).resolve(module.fileName("module")),
            """
            {
              "formatVersion": "1.1",
              "component": {"group": "%1$s", "module": "%2$s", "version": "%3$s",
                "attributes": {"org.gradle.status": "release"}},
              "variants": [
                {"name": "apiElements",
                  "attributes": {"org.gradle.category": "library", "org.gradle.dependency.bundling": "external",
                    "org.gradle.libraryelements": "jar", "org.gradle.usage": "java-api"},
                  "dependencies": [%4$s], "files": [%5$s]},
                {"name": "runtimeElements",
                  "attributes": {"org.gradle.category": "library", "org.gradle.dependency.bundling": "external",
                    "org.gradle.libraryelements": "jar", "org.gradle.usage": "java-runtime"},
                  "dependencies": [%4$s], "files": [%5$s]}
              ]
            }
            """.formatted(module.group(), module.name(), module.version(), dependencies, file)
        );
    }

    /**
     * Publishes a BOM that manages the given module versions.
     *
     * @param coordinates BOM coordinates
     * @param managed coordinates whose versions the BOM sets
     *
     * @throws IOException when the BOM cannot be written
     */
    void bom(final String coordinates, final List<String> managed) throws IOException {
        final Module module = Module.parse(coordinates);
        final String entries = managed.stream().map(Module::parse).map(LocalRepository::dependencyElement).collect(
            Collectors.joining()
        );
        Files.createDirectories(module.directory(root));
        Files.writeString(
            module.directory(root).resolve(module.fileName("pom")),
            """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <groupId>%s</groupId>
              <artifactId>%s</artifactId>
              <version>%s</version>
              <packaging>pom</packaging>
              <dependencyManagement><dependencies>%s</dependencies></dependencyManagement>
            </project>
            """.formatted(module.group(), module.name(), module.version(), entries)
        );
    }

    /**
     * Compiles a module's sources against the repository's JARs and packages them.
     *
     * @param module module being published
     * @param sources Java sources keyed by their path below the source root
     *
     * @throws IOException when compilation output cannot be written
     */
    private void writeJar(final Module module, final Map<String, String> sources) throws IOException {
        final Path sourceRoot = work.resolve(module.name() + "-" + module.version() + "/src");
        final Path classes = work.resolve(module.name() + "-" + module.version() + "/classes");
        Files.createDirectories(classes);
        final List<String> arguments = new ArrayList<>(List.of("-d", classes.toString(), "-cp", repositoryJars()));
        for (final Map.Entry<String, String> source : sources.entrySet()) {
            final Path file = sourceRoot.resolve(source.getKey());
            Files.createDirectories(Objects.requireNonNull(file.getParent()));
            Files.writeString(file, source.getValue());
            arguments.add(file.toString());
        }
        final JavaCompiler compiler = Objects.requireNonNull(
            ToolProvider.getSystemJavaCompiler(), "Functional tests require a JDK with the system Java compiler."
        );
        assertEquals(
            0,
            compiler.run(
                null, null, null, arguments.toArray(String[]::new)
            ),
            "fixture module " + module + " compiles"
        );
        Files.createDirectories(module.directory(root));
        try (
            OutputStream file = Files.newOutputStream(module.directory(root).resolve(module.fileName("jar")));
            JarOutputStream jar = new JarOutputStream(file);
            Stream<Path> paths = Files.walk(classes)
        ) {
            for (final Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
                addEntry(jar, classes, path);
            }
        }
    }

    /**
     * Adds one compiled file to a JAR with a fixed timestamp.
     *
     * @param jar open JAR
     * @param classes root from which the entry name is derived
     * @param path compiled file
     *
     * @throws IOException when the entry cannot be written
     */
    private static void addEntry(final JarOutputStream jar, final Path classes, final Path path) throws IOException {
        final JarEntry entry = new JarEntry(classes.relativize(path).toString());
        entry.setTime(0L);
        jar.putNextEntry(entry);
        Files.copy(path, jar);
        jar.closeEntry();
    }

    /**
     * Writes a module's POM with compile-scope dependencies.
     *
     * @param module module being published
     * @param dependencies coordinates of its dependencies
     * @param marker text placed before the project element
     *
     * @throws IOException when the POM cannot be written
     */
    private void writePom(final Module module, final List<String> dependencies, final String marker)
    throws IOException {
        final String entries = dependencies.stream().map(Module::parse).map(LocalRepository::dependencyElement).collect(
            Collectors.joining()
        );
        Files.writeString(
            module.directory(root).resolve(module.fileName("pom")),
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              %s
              <modelVersion>4.0.0</modelVersion>
              <groupId>%s</groupId>
              <artifactId>%s</artifactId>
              <version>%s</version>
              <dependencies>%s</dependencies>
            </project>
            """.formatted(marker, module.group(), module.name(), module.version(), entries)
        );
    }

    /**
     * Returns the class path of every JAR currently in the repository.
     *
     * @return platform-separated JAR paths
     *
     * @throws IOException when the repository cannot be read
     */
    private String repositoryJars() throws IOException {
        if (!Files.isDirectory(root)) return "";
        try (Stream<Path> paths = Files.walk(root)) {
            return paths.filter(path -> path.toString().endsWith(".jar")).map(Path::toString).sorted().collect(
                Collectors.joining(java.io.File.pathSeparator)
            );
        }
    }

    /**
     * Writes one POM dependency element.
     *
     * @param module referenced module
     *
     * @return the element
     */
    private static String dependencyElement(final Module module) {
        return (
            "<dependency><groupId>%s</groupId><artifactId>%s</artifactId><version>%s</version></dependency>"
            .formatted(module.group(), module.name(), module.version())
        );
    }

    /**
     * Maven coordinates of one fixture module.
     *
     * @param group group identifier
     * @param name artifact identifier
     * @param version version
     */
    private record Module(String group, String name, String version) {
        /**
         * Parses {@code group:name:version}.
         *
         * @param coordinates coordinates text
         *
         * @return the coordinates
         */
        static Module parse(final String coordinates) {
            final String[] parts = coordinates.split(":", -1);
            assertEquals(3, parts.length, "fixture coordinates are group:name:version: " + coordinates);
            return new Module(parts[0], parts[1], parts[2]);
        }

        /**
         * Returns the module's directory in a Maven repository layout.
         *
         * @param repository repository root
         *
         * @return module version directory
         */
        Path directory(final Path repository) {
            return repository.resolve(group.replace('.', '/')).resolve(name).resolve(version);
        }

        /**
         * Returns the name of one of the module's files.
         *
         * @param extension file extension
         *
         * @return file name
         */
        String fileName(final String extension) {
            return name + "-" + version + "." + extension;
        }
    }
}
