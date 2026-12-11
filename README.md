# 2π Gradle Strict Dependencies

[![License](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)
[![Build checks](https://github.com/2pi-expressions/gradle-strict-dependencies/actions/workflows/check.yml/badge.svg)](https://github.com/2pi-expressions/gradle-strict-dependencies/actions/workflows/check.yml)
[![Gradle Plugin Portal](https://img.shields.io/gradle-plugin-portal/v/com.2pi-expressions.gradle.strict-dependencies?label=Gradle%20Plugin%20Portal)](https://plugins.gradle.org/plugin/com.2pi-expressions.gradle.strict-dependencies)

Source should compile only against what its project declares and what those declarations deliberately pass on.
Ordinary Gradle resolution also places much of a dependency's own dependency graph on the compiler classpath. That
convenience lets source accidentally import an undeclared library and turns an implementation detail of another
component into an unstable hidden API. A dependency upgrade or internal graph change can then break the consumer
even though the consumer's own build file never acknowledged the dependency.

`com.2pi-expressions.gradle.strict-dependencies` closes that hole for Java source sets:

- **A module passes on only itself, unless it says otherwise.** A project passes on what it declares as `api`, and
  a module published with Gradle module metadata passes on what that metadata marks as its API. A module described
  only by a Maven POM cannot say which of its dependencies belong to its API, so it passes on nothing to
  compilation. Its dependencies still run.
- **Compile and runtime agree on shared module versions.** Every source set's compile classpath uses the runtime
  version of a module present on both classpaths. Use `compileOnly` or `compileOnlyApi` for compiler-only
  dependencies. An explicit runtime exclusion also leaves the declared compile input available to javac.
- **Test source sets inherit what they name.** Gradle makes `test` inherit `main`; the plugin's
  `strictDependencies` block gives any other source set or JVM test suite the same relation to a source set it
  names.

A class that source names must therefore come from a declared dependency or from what it passes on. When javac needs
a class that source does not name, such as the supertype of a class from a POM-described library, javac reports
`class file for … not found`; declare that class's module directly. The runtime keeps the complete transitive
graph, so a library still runs with its own dependencies without the consumer duplicating them.
[Why strict dependencies](docs/why.md) explains the coupling this prevents and why earlier checks fell short.

## Catch accidental dependencies in AI-generated code

A coding agent may find a convenient class that happens to be available through another library. The new code
can compile today and break when that library changes its dependencies. With the plugin applied, Gradle
surfaces the missing direct dependency at compile time. The agent can then use an API the project already
declares or propose the new dependency for review. The ordinary build applies the same check to every change.
[Agent skill](skills/gradle-strict-dependencies/SKILL.md)

See [`AGENTS.md`](AGENTS.md) and the [documentation index](docs/README.md).

## Apply it

The published plugin runs on Gradle 9.9.1 with Java 17 or newer. The consuming project can target its own Java version.

Once a release is available, use its version with the plugin ID in your Gradle build. Before then you can
try it from source with JDK 25 and the [development setup](#development-setup). In the consuming build's
settings file, add `pluginManagement { includeBuild("/path/to/gradle-strict-dependencies") }` and point
it at your checkout. Apply the plugin beside the Java plugin.
The functional test suite extracts and executes the following example.

<!-- tested-snippet:basic-build:start -->
```kotlin
plugins {
    `java-library`
    id("com.2pi-expressions.gradle.strict-dependencies")
}

dependencies {
    implementation(project(":api"))
    compileOnly(project(":annotations"))
    runtimeOnly(project(":runtime-provider"))
}
```
<!-- tested-snippet:basic-build:end -->

Each dependency is declared once in its ordinary Gradle bucket. The plugin retains runtime transitivity and uses the usual Gradle configurations for the source sets below.

## Java source layout

Applying the plugin to a Java subproject configures this layout, including the `api` source set and
the generated-source directories. Each row compiles separately. Create the directories you use.

| Source set | Authored Java | Generated Java | Compiled project code available |
|---|---|---|---|
| `api` | `src/api/java` | `src/api-generated/java` | |
| `main` | `src/main/java` | `src/main-generated/java` | `api` |
| `test` | `src/test/java` | `src/test-generated/java` | `api` and `main` |

Declare dependencies specific to API compilation with the API source set's Gradle configurations such as
`apiImplementation` and `apiCompileOnly`. With `java-library`, dependencies declared in `api` and `compileOnlyApi`
are also available to the API source set and passed on to consumers. The standard `test` phase also sees the production
phases’ compile-only declarations. A generator should declare its output directory and connect its
task to the corresponding compilation. The repository ignores `src/*-generated/`.

The regular JAR contains API and implementation output. For a Gradle project dependency, the Java classes variant
also supplies both class directories, so compiling another project can use them directly. This convention
preserves Gradle's ordinary project dependency selection.

## Inherit another source set

To let another test source set build on `test` as `test` builds on `main`, name the relation. The functional test
suite also runs this example.

<!-- tested-snippet:inheritance-build:start -->
```kotlin
plugins {
    java
    id("com.2pi-expressions.gradle.strict-dependencies")
}

val integrationTest = sourceSets.create("integrationTest")

strictDependencies {
    sourceSet("integrationTest") { inherits("test") }
}
```
<!-- tested-snippet:inheritance-build:end -->

`integrationTest` then has `test`'s `implementation` and `runtimeOnly` declarations, which include `main`'s, and
compiles and runs with the output of `test` and `main`. It also compiles against `main`'s `compileOnlyApi`, as
`test` does. As with Gradle's own `test`-to-`main` relation, `compileOnly` declarations, annotation processors and
classpath changes made directly on a source set are not inherited. A JVM test suite is a source set and is named
the same way. For test support shared between projects, use Gradle's `java-test-fixtures` plugin.

The diagram shows how one set of declarations serves the compiler and the runtime.

```mermaid
flowchart LR
    Declared["Declared dependencies"] --> Runtime["Runtime classpath: full transitive graph"]
    Declared --> Compile["Compile classpath: declared modules and what they pass on"]
    Runtime -->|Selected versions| Compile
    Compile --> Javac["Java compiler"]
```

See [`docs/design.md`](docs/design.md) for the mechanism, limits and rejected shortcuts. See
[`docs/qualification.md`](docs/qualification.md) for the retained evidence.

## Development setup

Use JDK 25 for the source build. See the [release guide](docs/contributors/releasing.md) for the Javadoc toolchain.
Put the required checkouts in one parent directory under these names.

```text
workspace/
    gradle-strict-dependencies/
    gradle-build-identity/
    gradle-java-conventions/
    java-quality-gates/
    code-humanizer-java/
```

Check out the sibling repositories listed in [build-inputs.json](build-inputs.json).
[Gradle Build Identity](https://github.com/2pi-expressions/gradle-build-identity) · [Gradle Java Conventions](https://github.com/2pi-expressions/gradle-java-conventions) · [Java Quality Gates](https://github.com/2pi-expressions/java-quality-gates) · [Code Humanizer for Java](https://github.com/2pi-expressions/code-humanizer-java)

Run Gradle from the gradle-strict-dependencies checkout.

## Build and test

From the repository root, run:

```sh
./gradlew check
```


The functional tests run nested Gradle builds. A case about what the plugin changes runs once with the plugin and
once without it; a case about the plugin's own block runs only with it. Several cases expect `javac` to reject an
import in the build with the plugin; that expected nested failure is a passing outer test.

[License](LICENSE) · [Attribution](NOTICE)

## Behind the project

[How Gradle Strict Dependencies came to be](docs/provenance.md)

[Build and release](docs/contributors/releasing.md)
