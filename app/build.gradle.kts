plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.zenx.chess"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.zenx.chess"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.gradleProperty("zenxCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("zenxVersion").getOrElse("1.0.0")
        ndk { abiFilters += "arm64-v8a" }
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxHeapSize = "2g"
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging.jniLibs {
        useLegacyPackaging = true
        keepDebugSymbols += "**/libstockfish.so"
    }
}
kotlin { jvmToolchain(17) }

val prepareEngine by tasks.registering(Exec::class) {
    workingDir(rootDir)
    commandLine("bash", "tools/stockfish.sh", "android")
}
tasks.named("preBuild") { dependsOn(prepareEngine) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("junit:junit:4.13.2")
}
