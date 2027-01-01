plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}
val enabledGames = providers.gradleProperty("partyGames").orElse("who-am-i").get()
    .split(',').map(String::trim).filter(String::isNotEmpty).toSet()
require(enabledGames.all { it == "who-am-i" }) { "Unknown partyGames module" }

android {
    sourceSets.getByName("main").java.srcDir(
        if ("who-am-i" in enabledGames) "src/registrations/whoami" else "src/registrations/empty"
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
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
