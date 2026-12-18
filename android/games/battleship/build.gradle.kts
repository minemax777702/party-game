plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
}
kotlin { jvmToolchain(17) }
dependencies {
    api(project(":game-contract"))
    testImplementation(project(":game-engine"))
    testImplementation("junit:junit:4.13.2")
}
