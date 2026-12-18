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
        versionCode = providers.environmentVariable("PARTY_VERSION_CODE").orNull?.toInt() ?: 4
        versionName = "0.8.0"
    }
    val signingPath = providers.environmentVariable("PARTY_SIGNING_FILE").orNull
    if (signingPath != null) {
        signingConfigs.create("distribution") {
            storeFile = file(signingPath)
            storePassword = providers.environmentVariable("PARTY_SIGNING_PASSWORD").get()
            keyAlias = providers.environmentVariable("PARTY_SIGNING_ALIAS").get()
            keyPassword = providers.environmentVariable("PARTY_SIGNING_KEY_PASSWORD").get()
        }
        buildTypes.getByName("release") {
            signingConfig = signingConfigs.getByName("distribution")
        }
    }
    sourceSets {
        getByName("main").java.srcDirs("../lobby/src/main/kotlin", "../game-engine/src/main/kotlin", "../server/src/main/kotlin", "../games/quiz/src/main/kotlin", "../games/word-duel/src/main/kotlin", "../games/battleship/src/main/kotlin", "../games/reaction/src/main/kotlin")
        getByName("main").assets.srcDir("../../web/dist")
        getByName("main").java.srcDir(layout.buildDirectory.dir("generated/wordDictionary"))
        getByName("test").java.srcDirs("../lobby/src/test/kotlin", "../game-engine/src/test/kotlin", "../games/quiz/src/test/kotlin", "../games/word-duel/src/test/kotlin", "../games/battleship/src/test/kotlin", "../games/reaction/src/test/kotlin")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core:1.13.1")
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
    inputs.dir(webDirectory.dir("scripts"))
    inputs.file(webDirectory.file("package.json"))
    inputs.file(webDirectory.file("vite.config.js"))
    inputs.file(webDirectory.file("tailwind.config.js"))
    inputs.file(webDirectory.file("postcss.config.js"))
    inputs.file(webDirectory.file("index.html"))
    outputs.dir(webDirectory.dir("dist"))
}
val dictionaryOutput = layout.buildDirectory.file("generated/wordDictionary/GeneratedWordDictionary.kt")
val generateWordDictionary by tasks.registering(Exec::class) {
    workingDir(webDirectory.asFile)
    commandLine("node", "scripts/generate-word-dictionary.js", dictionaryOutput.get().asFile.absolutePath)
    inputs.files(webDirectory.file("scripts/generate-word-dictionary.js"),
        webDirectory.file("scripts/word-dictionary.js"), webDirectory.file("scripts/word-sources.json"))
    outputs.file(dictionaryOutput)
}
tasks.named("preBuild") { dependsOn(buildWeb, generateWordDictionary) }
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    dependsOn(generateWordDictionary)
}
