plugins {
    id("net.neoforged.moddev")
}

val modId = property("mod_id") as String
val javaVersion = (property("java_version") as String).toInt()
version = "${property("mod_version")}+${sc.current.version}"
base.archivesName = "$modId-neoforge"

java.toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)

// core/ is a standalone plain-Java project; its sources are compiled straight into the mod jar.
sourceSets.main {
    java.srcDir(rootProject.file("core/src/main/java"))
    resources.srcDir(rootProject.file("core/src/main/resources"))
}

neoForge {
    version = property("neoforge_version") as String
    parchment {
        minecraftVersion = sc.current.version
        mappingsVersion = property("parchment_version") as String
    }
    mods.register(modId) { sourceSet(sourceSets.main.get()) }
    runs.register("client") {
        client()
        gameDirectory = rootProject.file("run")
    }
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "minecraft" to project.property("mc_compat") as String,
        "java" to javaVersion.toString(),
    )
    inputs.properties(props)
    filesMatching(listOf("META-INF/neoforge.mods.toml", "*.mixins.json")) { expand(props) }
    exclude("fabric.mod.json", "splitchat.fabric.mixins.json")
}
