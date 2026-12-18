plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
}
kotlin { jvmToolchain(17) }
dependencies {
    api(project(":game-contract"))
    api(project(":reaction"))
    api(project(":battleship"))
    api(project(":word-duel"))
    testImplementation("junit:junit:4.13.2")
}
