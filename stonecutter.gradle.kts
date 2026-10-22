plugins {
    id("dev.kikugie.stonecutter")
}

stonecutter active "1.21.1-neoforge"

stonecutter parameters {
    // Lets source files use `//? if fabric {` / `//? if neoforge {`.
    constants.match(current.project.substringAfter('-'), "fabric", "neoforge")
}
