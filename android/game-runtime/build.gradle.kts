plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}
android {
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
    implementation(project(":quiz"))
    implementation(project(":game-engine"))
    implementation(project(":reaction"))
    implementation(project(":word-duel"))
    implementation(project(":battleship"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
