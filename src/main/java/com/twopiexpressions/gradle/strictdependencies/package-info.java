// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

/**
 * Provides the Gradle convention that lets source compile only against what it declares and what those declarations
 * pass on, at the versions it runs with.
 *
 * <p>Apply {@code com.2pi-expressions.gradle.strict-dependencies} with a Gradle JVM plugin. Modules described only by
 * a Maven POM pass nothing on to compilation, each compile classpath takes its versions from its runtime classpath,
 * and the {@code strictDependencies} extension declares source-set inheritance.</p>
 */
@org.jspecify.annotations.NullMarked
package com.twopiexpressions.gradle.strictdependencies;
