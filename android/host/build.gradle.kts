import javax.inject.Inject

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

@CacheableTask
abstract class BuildWebTask : DefaultTask() {
    @get:Internal
    abstract val webRoot: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val nodeVersion: Property<String>

    @get:Input
    abstract val npmVersion: Property<String>

    @get:Input
    abstract val partyGames: Property<String>

    @get:OutputDirectory
    abstract val destination: DirectoryProperty

    @get:Inject
    abstract val execOperations: org.gradle.process.ExecOperations

    @TaskAction
    fun build() {
        execOperations.exec {
            workingDir(webRoot.get().asFile)
            environment("PARTY_GAMES", partyGames.get())
            commandLine("npm", "run", "build")
        }
    }
}

class MissingWebLock : org.gradle.api.specs.Spec<Task> {
    override fun isSatisfiedBy(element: Task): Boolean = true
}

val webDirectory = rootProject.layout.projectDirectory.dir("web")
val prebuiltWeb = providers.gradleProperty("prebuiltWeb").map { it.toBoolean() }.orElse(false)

val buildWeb by tasks.registering(BuildWebTask::class) {
    webRoot.set(webDirectory)
    sources.from(webDirectory.asFileTree.matching {
        include("src/**", "scripts/**", "public/**", "package.json", "package-lock.json", "vite.config.*", "tailwind.config.*", "postcss.config.*", "index.html")
    })
    nodeVersion.set(providers.exec { commandLine("node", "--version") }.standardOutput.asText.map { it.trim() })
    npmVersion.set(providers.exec { commandLine("npm", "--version") }.standardOutput.asText.map { it.trim() })
    partyGames.set(providers.gradleProperty("partyGames").orElse("who-am-i,own-quiz"))
    destination.set(webDirectory.dir("dist"))
    if (!webDirectory.file("package-lock.json").asFile.isFile) {
        outputs.doNotCacheIf("Dependency lockfile is missing", MissingWebLock())
    }
}

tasks.named("preBuild") {
    if (!prebuiltWeb.get()) {
        dependsOn(buildWeb)
    } else {
        inputs.file(webDirectory.file("dist/index.html"))
    }
}
