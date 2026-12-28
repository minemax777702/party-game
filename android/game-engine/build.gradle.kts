import org.gradle.api.artifacts.component.ProjectComponentIdentifier

plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
}
kotlin { jvmToolchain(17) }
dependencies {
    api(project(":game-contract"))
    testImplementation("junit:junit:4.13.2")
}

val verifyEngineDependencies by tasks.registering {
    group = "verification"
    description = "Checks that the game engine depends only on the game contract."

    doLast {
        val allowedProjects = setOf(project.path, ":game-contract")
        val checkedConfigurations = listOf(
            "compileClasspath", "runtimeClasspath", "testCompileClasspath", "testRuntimeClasspath"
        )
        val forbidden = checkedConfigurations.flatMap { name ->
            configurations.getByName(name).incoming.resolutionResult.allComponents.mapNotNull { component ->
                val id = component.id as? ProjectComponentIdentifier ?: return@mapNotNull null
                if (id.projectPath in allowedProjects) null else "$name -> ${id.projectPath}"
            }
        }.distinct()

        check(forbidden.isEmpty()) {
            "game-engine must not depend on other project modules:\n" + forbidden.joinToString("\n")
        }
    }
}

tasks.named("test") { dependsOn(verifyEngineDependencies) }
tasks.named("check") { dependsOn(verifyEngineDependencies) }
