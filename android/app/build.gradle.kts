plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The web dashboard is the single source of truth: bundle the repo-root
// index.html into the APK's assets on every build so the two never drift.
val syncWebAssets = tasks.register<Copy>("syncWebAssets") {
    from(rootProject.projectDir.parentFile.resolve("index.html"))
    into(layout.buildDirectory.dir("generated/webassets"))
}

android {
    namespace = "io.basdhaweio.weatherterminal"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.basdhaweio.weatherterminal"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/webassets"))

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

tasks.named("preBuild") {
    dependsOn(syncWebAssets)
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.webkit:webkit:1.12.1")
}
