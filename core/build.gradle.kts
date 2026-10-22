// Plain-Java core: filter engine, config, rule editor server. No Minecraft imports allowed here.
// Built and tested standalone (`./gradlew -p core test`); the mod nodes compile these sources directly.
plugins {
    java
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

repositories {
    mavenCentral()
}

dependencies {
    // Minecraft ships Gson 2.10.1+ at runtime; compileOnly here so the mod jars don't bundle it.
    compileOnly("com.google.code.gson:gson:2.10.1")
    testImplementation("com.google.code.gson:gson:2.10.1")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
