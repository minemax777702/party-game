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
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt")
            )
        }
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
        getByName("main").assets.srcDir("../../web/dist")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core:1.13.1")
    implementation(project(":server"))
    implementation(project(":game-runtime"))
}

val webDirectory = rootProject.layout.projectDirectory.dir("web")

val prebuiltWeb = providers.gradleProperty("prebuiltWeb").map { it.toBoolean() }.orElse(false)

val hasWebLock = webDirectory.file("package-lock.json").asFile.isFile

val buildWeb by tasks.registering(Exec::class) {
    workingDir(webDirectory.asFile)
    commandLine("npm", "run", "build")

    inputs.files(
        webDirectory.asFileTree.matching {
            include("src/**")
            include("scripts/**")
            include("public/**")
            include("package.json")
            include("package-lock.json")
            include("vite.config.*")
            include("tailwind.config.*")
            include("postcss.config.*")
            include("index.html")
        }
    ).withPathSensitivity(PathSensitivity.RELATIVE)

    inputs.property("nodeVersion", providers.exec { commandLine("node", "--version") }.standardOutput.asText.map { it.trim() })
    inputs.property("npmVersion", providers.exec { commandLine("npm", "--version") }.standardOutput.asText.map { it.trim() })
    outputs.dir(webDirectory.dir("dist"))
    outputs.cacheIf { hasWebLock }
}

tasks.named("preBuild") {
    if (!prebuiltWeb.get()) {
        dependsOn(buildWeb)
    } else {
        inputs.file(webDirectory.file("dist/index.html"))
    }
}
