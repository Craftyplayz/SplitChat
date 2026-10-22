pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.neoforged.net/releases/")
        maven("https://maven.kikugie.dev/releases")
    }
    val loom_version: String by settings
    val moddev_version: String by settings
    plugins {
        id("net.fabricmc.fabric-loom") version loom_version
        id("net.neoforged.moddev") version moddev_version
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.9.8"
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

stonecutter {
    create(rootProject) {
        // A node is "<minecraft>-<loader>", built by build.<loader>.gradle.kts with versions/<node>/gradle.properties.
        // To add one: add a line here and create that properties file.
        fun node(minecraft: String, loader: String) =
            version("$minecraft-$loader", minecraft).buildscript("build.$loader.gradle.kts")

        node("1.21.1", "neoforge")
        node("26.3", "fabric")
        vcsVersion = "1.21.1-neoforge"
    }
}

rootProject.name = "SplitChat"
