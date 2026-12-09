# What compilation may see

## Required behavior

- javac receives what a source set declares and what those declarations pass on. A module passes on only itself
  unless it says otherwise. A project says so with `api` or `compileOnlyApi`; a module published with Gradle module
  metadata says so in that metadata. A module described only by a Maven POM cannot say it, so it passes on nothing.
- When javac needs a class that the source does not name, such as a supertype or a type in a signature of a class
  that is not passed on, the consumer declares that class's module directly. This is rare and accepted for now.
- Each module present in both classpaths uses its runtime version for compilation. A declaration can supply
  a compile input independently of runtime membership. The normal declaration for that use is `compileOnly` or
  `compileOnlyApi`; Gradle also permits an explicit exclusion on the runtime classpath.

Declarations stay in Gradle's ordinary `api`, `implementation`, `compileOnly`, `runtimeOnly` and source-set-specific
buckets, once each.

## Mechanism

Gradle already keeps a project's `implementation` dependencies away from its consumers' compilers and passes on its
`api`. It reads the same split from Gradle module metadata. What it lacks for this rule is a split for POM-described
modules and a version guarantee, so the plugin applies those rules and connects the source sets:

1. **POM-described modules pass on nothing.** A component metadata rule, `PomCompileScopeRule`, runs for every
   resolved module. When the module's metadata came from a POM, the rule empties the dependencies of the
   `compile` variant that Gradle derives from it. The `runtime` variant, dependency constraints and every module
   described by Gradle module metadata are untouched. The functional tests show both kinds of module.
2. **Compile versions come from the runtime classpath.** For every source set, the compile classpath resolves
   consistently with the same source set's runtime classpath (`shouldResolveConsistentlyWith`). Gradle resolves the
   runtime classpath first and uses its selected versions for compilation, so a module on both is the same version
   on both. The compile classpath otherwise resolves as Gradle resolves it, so BOMs, constraints, substitutions,
   parents and attributes added at any time, including by other plugins, apply as they would without the plugin.
3. **Inheritance is declared.** The `strictDependencies` extension makes a named source set inherit another's
   `implementation` and `runtimeOnly` declarations and its output, including the output that source set inherits
   in turn. Gradle's own `test`-to-`main` relation counts, so inheriting `test` also brings `main`'s output, and
   every inherited source set's `compileOnlyApi` is compiled against, as `test` compiles against `main`'s.
   `compileOnly`, annotation processors and classpath changes made directly on a source set are not inherited, as
   Gradle does not inherit them from `main` into `test`. An unknown source set or a cycle fails the build.

4. **API, implementation and tests compile separately.** The plugin adds an `api` Java source set inside the
   Gradle subproject, makes `main` compile against its output, and makes `test` compile against both. Each source
   set also reads its matching `src/<name>-generated/java` directory. Its API class output is included in the
   regular JAR and in the classes variant for direct Gradle project compilation. The standard `test` phase
   additionally inherits the production phases’ compile-only declarations. Custom inheritance keeps the
   behavior in item 3.

## Limits

- The POM rule is registered on each project. A build whose settings make Gradle prefer or require settings-level
  component metadata rules (`dependencyResolutionManagement.rulesMode`) ignores or rejects it; no 2π build does so.
- Modules described by Ivy metadata are left as Gradle resolves them.
- A build's own component metadata rule that adds or changes a module's API variant states what that module passes
  on, just as a project's `api` does; the plugin does not override it.
- A build must not also make runtime classpaths follow compile classpaths
  (`java.consistentResolution.useCompileClasspathVersions()`); the two directions together form a cycle.
- Only Java source sets are tested. Another JVM compiler that reads a source set's compile classpath sees the same
  modules, but no case shows it.
