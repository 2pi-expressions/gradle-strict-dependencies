// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

import com.twopiexpressions.humanizer.java.gradle.TwoPiHumanizerExtension
import org.gradle.api.tasks.testing.Test

plugins {
    id("com.gradle.plugin-publish") version "2.2.1"
    id("com.2pi-expressions.gradle.build-identity")
    `maven-publish`
    id("com.2pi-expressions.humanizer.java")
    `java-gradle-plugin`
    id("com.2pi-expressions.java-quality")
    id("com.2pi-expressions.java-supply-chain") apply false
}

group = "com.2pi-expressions.gradle"
apply(plugin = "com.2pi-expressions.java-supply-chain")

tasks.withType<Jar>().configureEach {
    from(files("LICENSE", "NOTICE")) { into("META-INF") }
}

extensions.configure<TwoPiHumanizerExtension> {
    configFile.set(layout.projectDirectory.file("../java-quality-gates/config/humanizer.yml"))
}

dependencies {
    testImplementation(gradleTestKit())
}

val releaseJavadoc = javaToolchains.javadocToolFor {
    languageVersion.set(JavaLanguageVersion.of(25))
    vendor.set(JvmVendorSpec.ADOPTIUM)
}
tasks.withType<Javadoc>().configureEach {
    javadocTool.set(releaseJavadoc)
    (options as StandardJavadocDocletOptions).addBooleanOption("-no-fonts", true)
}

tasks.named<JavaCompile>("compileJava") {
    options.release.set(17)
}

tasks.named<JavaCompile>("compileTestJava") {
    options.release.set(17)
}

tasks.withType<Test>().configureEach {
    val testJava = providers.gradleProperty("testJava").map(String::toInt)
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(testJava.map(JavaLanguageVersion::of).orElse(java.toolchain.languageVersion))
    })
    systemProperty("twopi.strictDependencies.projectDir", projectDir.absolutePath)
}

gradlePlugin {
    website.set("https://github.com/2pi-expressions/gradle-strict-dependencies")
    vcsUrl.set("https://github.com/2pi-expressions/gradle-strict-dependencies.git")
    plugins.configureEach {
        tags.set(listOf("java", "dependencies", "classpath"))
    }
    plugins {
        create("strictDependencies") {
            id = "com.2pi-expressions.gradle.strict-dependencies"
            implementationClass =
                "com.twopiexpressions.gradle.strictdependencies.StrictDependenciesPlugin"
            displayName = "2π Gradle strict dependencies"
            description =
                "Restricts Java compilation to declared dependencies and what they pass on, at runtime versions."
        }
    }
}

tasks.named<com.gradle.publish.PublishTask>("publishPlugins") {
    val releaseTag = "v${project.version}"
    val publish = providers.environmentVariable("RELEASE_PUBLISH")
    val authority = providers.environmentVariable("TWOPI_BUILD_AUTHORITY")
    val actions = providers.environmentVariable("GITHUB_ACTIONS")
    val event = providers.environmentVariable("GITHUB_EVENT_NAME")
    val ref = providers.environmentVariable("GITHUB_REF")
    doFirst {
        if (!validateOnly.getOrElse(false)) {
            require(
                publish.orNull == "true" && authority.orNull == "official" &&
                    actions.orNull == "true" && event.orNull == "push" && ref.orNull == "refs/tags/$releaseTag"
            ) { "Plugin publication requires an enabled official GitHub tag push." }
        }
    }
}

dependencyLocking {
    lockAllConfigurations()
}


allprojects {
    pluginManager.withPlugin("maven-publish") {
        extensions.configure<PublishingExtension> {
            repositories.maven {
                name = "releaseStaging"
                url = rootProject.layout.buildDirectory.dir("release-maven").get().asFile.toURI()
            }
        }
    }
}

tasks.register("stageMavenPublications") {
    group = "publishing"
    description = "Assembles the versioned artifacts in the local release Maven repository."
    dependsOn(provider {
        allprojects.flatMap { module ->
            module.tasks.withType<org.gradle.api.publish.maven.tasks.PublishToMavenRepository>()
                .filter { it.repository.name == "releaseStaging" }
        }
    })
}

allprojects {
    pluginManager.withPlugin("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications.withType<MavenPublication>().configureEach {
                pom {
                    name.set(artifactId)
                    description.convention("Gradle Strict Dependencies")
                    url.set("https://github.com/2pi-expressions/gradle-strict-dependencies")
                    licenses {
                        license {
                            name.set("Apache License 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0")
                        }
                    }
                    developers {
                        developer {
                            id.set("authors")
                            name.set("The Gradle Strict Dependencies Authors")
                        }
                    }
                    scm {
                        url.set("https://github.com/2pi-expressions/gradle-strict-dependencies")
                        connection.set("scm:git:https://github.com/2pi-expressions/gradle-strict-dependencies.git")
                    }
                }
            }
        }
    }
}
