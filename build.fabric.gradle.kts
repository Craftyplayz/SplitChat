plugins {
    // Non-remapping Loom: Minecraft 26.x ships unobfuscated, so there is no mappings dependency.
    id("net.fabricmc.fabric-loom")
}

val modId = property("mod_id") as String
val javaVersion = (property("java_version") as String).toInt()
version = "${property("mod_version")}+${sc.current.version}"
base.archivesName = "$modId-fabric"

java.toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)

// core/ is a standalone plain-Java project; its sources are compiled straight into the mod jar.
sourceSets.main {
    java.srcDir(rootProject.file("core/src/main/java"))
    resources.srcDir(rootProject.file("core/src/main/resources"))
}

repositories {
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    implementation("net.fabricmc:fabric-loader:${property("fabric_loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
    compileOnly("maven.modrinth:modmenu:${property("modmenu_version")}")
}

loom {
    runConfigs.all { runDir = "../../run" }
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "minecraft" to project.property("mc_compat") as String,
        "java" to javaVersion.toString(),
    )
    inputs.properties(props)
    filesMatching(listOf("fabric.mod.json", "*.mixins.json")) { expand(props) }
    exclude("META-INF/neoforge.mods.toml")
}
