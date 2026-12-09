Follow [AGENTS.md](AGENTS.md) for project instructions.

<!-- BEGIN 2PI CODE HUMANIZER -->
## 2pi Code Humanizer

Before compiling or running tests after any Java edit, run `./gradlew :humanizerCheck` from the build root. If there are repairable findings, run `./gradlew :humanizerRepair` and review the diff. Resolve remaining diagnostics as directed by their `fix` lines and rerun `./gradlew :humanizerCheck` until it reports zero findings and errors.
<!-- END 2PI CODE HUMANIZER -->
