# Retained functional evidence

The project uses Gradle TestKit to construct disposable builds and exercises the packaged plugin rather than
calling its private implementation methods. Fixture modules are compiled and published to a local Maven repository
by the test, so the builds run offline.

Each case in the table writes the same build twice, once with the plugin and once without it. Where the plugin is
meant to change the result, the two results must differ; where it is meant to leave Gradle's behavior alone, they
must be the same. The cases listed after the table exercise behavior that exists only with the plugin, and run only
with it.

| Case | Without the plugin | With the plugin |
|---|---|---|
| Source names a type from a POM-described module's dependency (`PomPassOnTest`) | compiles | fails: `package … does not exist` |
| Source calls a method that a POM-described module's class inherits from its dependency | compiles | fails: `class file for … not found`; compiles once that module is declared |
| The POM-described module runs with its own dependency | runs | runs |
| Source names what a project's `api` and a Gradle-metadata module's API pass on (`GradlePassOnTest`) | compiles | compiles |
| Source names a project's `implementation` dependency | fails | fails |
| A runtime-only dependency raises a declared module's version (`VersionConsistencyTest`) | compiles against the lower version | compiles against the runtime's version |
| Modules compiled against but absent from the runtime | the compile-only BOM and API, and the lower version | only the compile-only BOM and API |
| A compile-only BOM selects a versionless compile-only module, and a parent configuration is added after the plugin | compiles | compiles |
| A transitive exclusion, a direct compile input excluded at runtime, and a forced version (`RuntimeClasspathTest`) | resolves the declared runtime graph and compiles the direct input | preserves the same runtime graph and compile input, and uses the same version for shared modules |
| A JVM test suite and a custom source set name test support, main code and a test dependency (`SourceSetInheritanceTest`) | fails | compiles and runs, when they inherit `test` |
| Another project's test fixtures (`TestFixturesTest`) | compile | compile, with the same result when only the fixtures are declared |

The plugin's own cases also show that an inheritance cycle or an unknown source set fails the build, that the
configuration cache is reused with inheritance and the POM rule in place, and that the README's two build snippets
run as written.

`JavaSourceLayoutTest` exercises all six Java directories, the API-to-implementation compilation boundary,
the API dependency declaration, test compilation, JAR contents and compilation against a Gradle project without running its JAR task.

These are same-author functional checks of the Gradle convention. They do not constitute independent assurance,
prove behavior on untested Gradle versions, or cover other JVM compilers.
