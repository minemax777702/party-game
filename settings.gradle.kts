pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "PartyGame"
include(":app")
project(":app").projectDir = file("android/host")
include(":game-contract")
project(":game-contract").projectDir = file("android/game-contract")
include(":game-engine")
project(":game-engine").projectDir = file("android/game-engine")
include(":lobby")
project(":lobby").projectDir = file("android/lobby")
include(":server")
project(":server").projectDir = file("android/server")

include(":game-runtime")
project(":game-runtime").projectDir = file("android/game-runtime")

include(":game-who-am-i")
project(":game-who-am-i").projectDir = file("android/game-who-am-i")

include(":game-own-quiz")
project(":game-own-quiz").projectDir = file("android/game-own-quiz")
