# Why strict dependencies

A module that uses a library should say so. Ordinary Gradle builds let it skip that: a library's own dependencies
are on the compiler's classpath too, so source can import a class that the module never declared it needed. This
project exists because that convenience quietly couples code in ways that are expensive to undo.

## Transitive dependencies leak

When a module compiles against everything its dependencies depend on, an indirect dependency becomes a direct one as
soon as some source imports it, without anyone deciding so. The coupling spreads: each module that does this ties
itself to another component's implementation choices, and its own consumers inherit the tie.

The result is code that is harder to change and harder to understand:

- **Hidden details become public.** Lower-level interfaces, classes, and even checked exceptions that a library
  meant to keep entirely behind its API end up in its consumers' code. The library can no longer change or remove
  them without breaking modules that were never supposed to see them.
- **Upgrades break at a distance.** A library that drops or replaces one of its own dependencies breaks consumers
  whose build files never mentioned that dependency.
- **The declared architecture stops being true.** The dependency declarations no longer describe what the code
  actually uses, so they cannot be trusted when reasoning about the design.

## Coding agents use whatever is there

An AI coding agent looks for the most convenient class that compiles, and it will find one through any dependency
on the classpath. Each such import is the kind of leak a careful developer might avoid but an agent has no reason
to. As more code is written this way, the constraint has to be enforced by the build rather than left to habit.

## Why existing checks were not enough

Other approaches exist, and each missed something:

- **Reporting instead of preventing.** Analyses that run after compilation report undeclared or unused
  dependencies, but the code still compiles, and a report is easy to ignore.
- **Ignoring the kinds of dependency.** A dependency can be exported as part of a module's API, used only by its
  implementation, needed only at compile time, or only at run time, and the same distinctions apply to tests.
  Each kind affects what is direct and what is transitive differently, and a check that treats them alike either
  forbids what should be allowed or allows what should not.
- **Separate configuration.** Allow-lists and rule files have to be maintained beside the build's own dependency
  declarations, drift from them, and miss what nobody thought to list.

## The approach

The plugin makes compilation itself the check. Each source set compiles only against the dependencies declared for
it, in Gradle's ordinary dependency buckets, and against what those dependencies deliberately pass on as their API.
A module that cannot say what it passes on, because only a Maven POM describes it, passes on nothing. The complete
transitive graph is still kept for running the code, and the compiler sees the same versions the code runs with. A
class that source names must come from a declared dependency or from an API it passes on, so a leak is a compile
error at the moment it is written, and the build files remain the one place that says what each module uses. The
[design](design.md) explains the mechanism and its limits.

## Where to go next

- The [README](../README.md) shows how to apply the plugin.
- The [qualification notes](qualification.md) describe how its behavior is tested.
