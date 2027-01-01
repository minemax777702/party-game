plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}
val enabledGames = providers.gradleProperty("partyGames").orElse("who-am-i,own-quiz").get()
    .split(',').map(String::trim).filter(String::isNotEmpty).toSet()
require(enabledGames.all { it in setOf("who-am-i", "own-quiz") }) { "Unknown partyGames module" }

android {
    sourceSets.getByName("main").java.srcDir(
        when {
            "who-am-i" in enabledGames && "own-quiz" in enabledGames -> "src/registrations/both"
            "who-am-i" in enabledGames -> "src/registrations/whoami"
            "own-quiz" in enabledGames -> "src/registrations/quiz"
            else -> "src/registrations/empty"
        }
    )
    namespace = "partygame.runtime"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(project(":server"))
    implementation(project(":game-engine"))
    if ("who-am-i" in enabledGames) implementation(project(":game-who-am-i"))
    if ("own-quiz" in enabledGames) implementation(project(":game-own-quiz"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
