# How Gradle Strict Dependencies came to be

I've worked on dependency boundaries both personally and at work, and I've had
to put the same principles into practice more than once. It's easy for everyday
shortcuts to undo a decision about how the software is put together. I wanted
someone reading a build to be able to tell what a module actually relied on and
get feedback as soon as that record stopped being accurate.

The broad idea will be familiar to anyone who has worked with dependency
checks. What made me want to put this one out was the particular boundary I
needed the compiler to enforce. I want it to matter while someone's making the
change, and I want a dependency's own runtime setup to keep working. Putting
that into a plugin gives other Gradle users a way to try it against builds and
practices I'd never see in my own work.
[Why strict dependencies](why.md)

## The work of verifying the plugin

Modern tooling makes it very easy to pick an import that happens to compile,
especially when an agent can propose it in seconds. AI also made it feasible
for me to rework the tools, cases and explanations in the time I had. The value
of making the result usable by others made the effort worthwhile. I
deliberately invested heavily in testing against real Gradle builds to combat
slop and catch other quality problems. A patch can look tidy and compile while
weakening a dependency boundary or breaking a runtime use that the author never
tried. I wanted tests that would catch both.

The functional suite builds small projects with Gradle and runs the packaged
plugin. For the main cases the same build runs with and without the plugin, so
the test can show which result must change and which should stay the same. It
checks compilation failures as well as successful runtime execution. It also
runs the build snippets from the README, so an example someone pastes into
their own project has been exercised. I personally focused on the dependency
model and important implementation changes. My line-by-line review covered part
of the source.
[Read the functional test evidence](qualification.md)

Documentation needed its own care. A user should be able to tell why an import
failed, when a declaration is the right fix, and how to reproduce a surprising
result. The design and evidence are written down for that purpose. The release
workflow is set up to stage a versioned plugin for inspection so the tested
package can be the one people apply to their builds.
[How the plugin works](design.md) · [Build and release](contributors/releasing.md)

## What I hope others get from it

I'd start with a small build and look at what the compiler says. You can do
that yourself, or ask an agent to explain the same result if you're curious
about using one. Even an agent you already trust can miss where an import came
from. The build makes that visible while the change is still easy to
understand. For maintainers who already have a clear idea of what a module
should be allowed to use, the plugin gives them a way to put that decision into
the build.

## A shared home for the work

I use the plugin in my own Java builds and will probably make changes when I
see a need.

I’d be grateful for feedback and contributions. The 2π Expressions profile
explains why I wanted a common home for this work.
[About 2π Expressions](https://github.com/2pi-expressions)
