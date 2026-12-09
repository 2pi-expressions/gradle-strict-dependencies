# Gradle strict-dependencies plugin agent route

Use the project-owned
[`gradle-strict-dependencies` skill](skills/gradle-strict-dependencies/SKILL.md) for adoption and troubleshooting.

Read [`README.md`](README.md) and [`docs/design.md`](docs/design.md) before changing the dependency boundary.

Every behavior change needs retained functional evidence that runs the case with and without the plugin: what
compilation may see, transitive runtime resolution, compile versions matching runtime versions, and
platform/constraint version selection. Do not duplicate declarations between compile and runtime configurations,
make declarable buckets non-transitive, or weaken a negative compilation case to make a build pass.

<!-- BEGIN 2PI CODE HUMANIZER -->
## 2pi Code Humanizer

Before compiling or running tests after any Java edit, run `./gradlew :humanizerCheck` from the build root. If there are repairable findings, run `./gradlew :humanizerRepair` and review the diff. Resolve remaining diagnostics as directed by their `fix` lines and rerun `./gradlew :humanizerCheck` until it reports zero findings and errors.
<!-- END 2PI CODE HUMANIZER -->
