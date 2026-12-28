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
    testImplementation("junit:junit:4.13.2")
    implementation(project(":server"))
    implementation(project(":game-runtime"))
    testImplementation(project(":lobby"))
    testImplementation(project(":game-engine"))
    implementation("com.google.zxing:core:3.5.3")
}

val webDirectory = rootProject.layout.projectDirectory.dir("web")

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
            exclude("public/music/**")
        }
    ).withPathSensitivity(PathSensitivity.RELATIVE)

    outputs.dir(webDirectory.dir("dist"))
}

tasks.named("preBuild") {
    dependsOn(buildWeb)
}
