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
        versionCode = 3
        versionName = "0.2.1"
    }
    sourceSets {
        getByName("main").java.srcDirs("../lobby/src/main/kotlin", "../game-engine/src/main/kotlin", "../server/src/main/kotlin")
        getByName("main").assets.srcDir("../../web/dist")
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

val webDirectory = rootProject.layout.projectDirectory.dir("web")
val buildWeb by tasks.registering(Exec::class) {
    workingDir(webDirectory.asFile)
    commandLine("npm", "run", "build")
    inputs.dir(webDirectory.dir("src"))
    inputs.file(webDirectory.file("package.json"))
    inputs.file(webDirectory.file("vite.config.js"))
    inputs.file(webDirectory.file("tailwind.config.js"))
    inputs.file(webDirectory.file("postcss.config.js"))
    inputs.file(webDirectory.file("index.html"))
    outputs.dir(webDirectory.dir("dist"))
}
tasks.named("preBuild") { dependsOn(buildWeb) }
