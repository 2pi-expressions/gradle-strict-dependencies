// SPDX-FileCopyrightText: 2026 The Gradle Strict Dependencies Authors
//
// SPDX-License-Identifier: Apache-2.0

pluginManagement {
    includeBuild("../gradle-build-identity")
    includeBuild("../code-humanizer-java") {
        name = "twopi-code-humanizer-java"
    }
    includeBuild("../gradle-java-conventions") {
        name = "twopi-gradle-java-conventions"
    }
    repositories {
        gradlePluginPortal()
    }
    plugins {
        id("net.ltgt.errorprone") version "5.2.0"
    }
}

includeBuild("../code-humanizer-java/annotations") {
    name = "twopi-code-humanizer-java-annotations"
    dependencySubstitution {
        substitute(module("com.2pi-expressions.humanizer:twopi-humanizer-java-annotations"))
            .using(project(":"))
    }
}

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../gradle-java-conventions/gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "twopi-gradle-strict-dependencies"
