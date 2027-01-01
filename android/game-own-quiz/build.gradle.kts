plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
}
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":game-engine"))
    testImplementation("junit:junit:4.13.2")
}
