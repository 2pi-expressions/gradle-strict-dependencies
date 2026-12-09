---
name: gradle-strict-dependencies
description: Configure or troubleshoot the 2π Gradle plugin that prevents undeclared transitive dependencies from becoming compile-time dependencies.
---

# Gradle strict dependencies

Use this skill when a Gradle/JVM project must compile only against what it declares and what those declarations pass
on, at the versions it runs with.

From a Gradle strict-dependencies checkout, start at `README.md` for setup and `docs/design.md` for the rule and its
limits; use `docs/qualification.md` when changing resolution behavior or TestKit evidence


## Invariants

- Declare each dependency once in the ordinary source-set configuration. Do not duplicate declarations to construct
  separate compile and runtime graphs, and do not add per-dependency exclusions as a substitute for the plugin.
- A module passes on only itself unless it says otherwise: a project with `api` or `compileOnlyApi`, a published
  module in its Gradle module metadata. A module described only by a POM passes on nothing to compilation.
- Use `api` in your own project only for a dependency whose types appear in its public API.
- The compile classpath takes its versions from the runtime classpath. Do not also configure
  `java.consistentResolution.useCompileClasspathVersions()`.
- Make another test source set or JVM test suite inherit what it uses with
  `strictDependencies { sourceSet("integrationTest") { inherits("test") } }`; share test support between projects
  with `java-test-fixtures`.

## Reading a compile failure

- `package X does not exist` or `cannot find symbol` for a type the source names: declare the module that contains
  it, if the source should use it.
- `cannot access X` with `class file for X not found`, for a type the source does not name: javac needs it to read a
  class the source does use, such as its supertype or a type in one of its signatures. Declare X's module directly
  in the same bucket as the module that exposed it. If that exposing module is one of your own projects, declaring
  X's module there as `api` may be the better fix.

Run `./gradlew check` in this project after plugin changes and run the affected consumer build after adoption.
