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

val webDirectory = rootProject.layout.projectDirectory.dir("web")
val dictionaryOutput = layout.buildDirectory.file("generated/wordDictionary/GeneratedWordDictionary.kt")
val generateWordDictionary by tasks.registering(Exec::class) {
    workingDir(webDirectory.asFile)
    commandLine("node", "scripts/generate-word-dictionary.js", dictionaryOutput.get().asFile.absolutePath)
    inputs.files(webDirectory.file("scripts/generate-word-dictionary.js"),
        webDirectory.file("scripts/word-dictionary.js"), webDirectory.file("scripts/word-sources.json"))
    outputs.file(dictionaryOutput)
}
kotlin.sourceSets.named("main") { kotlin.srcDir(layout.buildDirectory.dir("generated/wordDictionary")) }
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach { dependsOn(generateWordDictionary) }
