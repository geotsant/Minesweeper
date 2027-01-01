plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

abstract class VerifyChangelogTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val changelogFile: RegularFileProperty

    @get:Input
    abstract val versionName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun verifyAndCopy() {
        val file = changelogFile.get().asFile
        val version = versionName.get().trim()
        if (!file.exists()) {
            throw GradleException("Missing CHANGELOG.md at ${file.absolutePath}")
        }
        val content = file.readText()
        val escaped = Regex.escape(version)
        val headingPattern = Regex("(?m)^##\\s+\\[?v?$escaped]?(?:\\s|$|-)")
        if (!headingPattern.containsMatchIn(content)) {
            throw GradleException(
                "CHANGELOG.md has no entry for version '$version'. " +
                    "Add a heading like '## [$version]' before building."
            )
        }
        val outDir = outputDir.get().asFile
        outDir.mkdirs()
        file.copyTo(outDir.resolve("CHANGELOG.md"), overwrite = true)
    }
}

android {
    namespace = "com.example.minesweeper"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.example.minesweeper"
        minSdk = 24
        targetSdk = 37
        versionCode = 4
        versionName = "3.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

val verifyAndBundleChangelog = tasks.register<VerifyChangelogTask>("verifyAndBundleChangelog") {
    changelogFile.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
    versionName.set(android.defaultConfig.versionName!!)
    outputDir.set(layout.buildDirectory.dir("generated/changelogAssets"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            verifyAndBundleChangelog,
            VerifyChangelogTask::outputDir
        )
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}