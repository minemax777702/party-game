import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction

plugins {
    id("org.jetbrains.kotlin.jvm")
    `java-library`
}

kotlin { jvmToolchain(17) }

dependencies {
    api(project(":game-contract"))
    testImplementation("junit:junit:4.13.2")
}

abstract class VerifyEngineDependencies : DefaultTask() {
    @get:Input
    abstract val forbiddenDependencies: ListProperty<String>

    @TaskAction
    fun verify() {
        val forbidden = forbiddenDependencies.get().distinct()
        check(forbidden.isEmpty()) {
            "game-engine must not depend on other project modules:\n" +
                forbidden.joinToString("\n")
        }
    }
}

val allowedProjects = setOf(project.path, ":game-contract")
val checkedConfigurations = listOf(
    "compileClasspath", "runtimeClasspath", "testCompileClasspath", "testRuntimeClasspath"
)

val verifyEngineDependencies by tasks.registering(VerifyEngineDependencies::class) {
    group = "verification"
    description = "Checks that the game engine depends only on the game contract."
    forbiddenDependencies.convention(emptyList())

    checkedConfigurations.forEach { name ->
        val components = configurations.getByName(name)
            .incoming.resolutionResult.rootComponent
        forbiddenDependencies.addAll(components.map { root ->
            val visited = mutableSetOf<org.gradle.api.artifacts.component.ComponentIdentifier>()
            val forbidden = mutableListOf<String>()
            fun visit(component: org.gradle.api.artifacts.result.ResolvedComponentResult) {
                if (!visited.add(component.id)) return
                val id = component.id as? ProjectComponentIdentifier
                if (id != null && id.projectPath !in allowedProjects) {
                    forbidden.add("$name -> ${id.projectPath}")
                }
                component.dependencies.forEach { dependency ->
                    when (dependency) {
                        is org.gradle.api.artifacts.result.ResolvedDependencyResult -> visit(dependency.selected)
                        is org.gradle.api.artifacts.result.UnresolvedDependencyResult -> throw dependency.failure
                    }
                }
            }
            visit(root)
            forbidden
        })
    }
}

tasks.named("test") { dependsOn(verifyEngineDependencies) }
tasks.named("check") { dependsOn(verifyEngineDependencies) }
