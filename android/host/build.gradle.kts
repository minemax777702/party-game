plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "partygame.host"
    compileSdk = 35
    defaultConfig {
        applicationId = "partygame.host"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    sourceSets {
        getByName("main").java.srcDirs("../lobby/src/main/kotlin", "../game-engine/src/main/kotlin", "../server/src/main/kotlin")
        getByName("main").assets.srcDir("../../web")
        getByName("test").java.srcDirs("../lobby/src/test/kotlin", "../game-engine/src/test/kotlin")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("org.java-websocket:Java-WebSocket:1.5.7")
    implementation("com.google.zxing:core:3.5.3")
}
