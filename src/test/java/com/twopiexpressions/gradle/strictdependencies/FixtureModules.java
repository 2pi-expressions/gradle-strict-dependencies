// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

package com.twopiexpressions.gradle.strictdependencies;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Fixture modules shared by several cases.
 */
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification = "Fixture files are written with LF line endings on every platform; javac and Gradle accept them."
)
final class FixtureModules {
    /**
     * Coordinates of the base module that other modules build on.
     */
    static final String BASE = "fixture:base:1.0";

    /**
     * Text that {@code Base.name()} returns, so output shows that the base module ran.
     */
    static final String BASE_NAME = "base-at-runtime";

    /**
     * Repository declaration for a fixture build script.
     */
    static final String REPOSITORY = """
        repositories {
            maven {
                url = uri("repo")
            }
        }
        """;

    /**
     * Prevents instances of the fixture catalogue.
     */
    private FixtureModules() {
    }

    /**
     * Publishes {@code fixture:base:1.0}, described only by a POM, whose class {@code fixture.base.Base} has a name.
     *
     * @param repository repository receiving the module
     *
     * @throws IOException when the module cannot be written
     */
    static void publishBase(final LocalRepository repository) throws IOException {
        repository.pomModule(
            BASE,
            List.of(),
            Map.of(
                "fixture/base/Base.java",
                    """
                package fixture.base;

                public class Base {
                    public String name() {
                        return "%s";
                    }
                }
                """.formatted(BASE_NAME)
            )
        );
    }
}
