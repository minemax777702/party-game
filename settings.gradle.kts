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
include(":quiz")
project(":quiz").projectDir = file("android/games/quiz")
include(":word-duel")
project(":word-duel").projectDir = file("android/games/word-duel")
include(":battleship")
project(":battleship").projectDir = file("android/games/battleship")
include(":reaction")
project(":reaction").projectDir = file("android/games/reaction")

include(":game-runtime")
project(":game-runtime").projectDir = file("android/game-runtime")
