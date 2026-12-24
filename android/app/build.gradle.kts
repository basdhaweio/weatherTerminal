plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The web dashboard is the single source of truth: bundle the repo-root
// index.html and its vendor/ libraries into the APK's assets on every build
// so the two never drift.
val syncWebAssets = tasks.register<Copy>("syncWebAssets") {
    from(rootProject.projectDir.parentFile) {
        include("index.html")
        include("vendor/**")
    }
    into(layout.buildDirectory.dir("generated/webassets"))
}

// Builds from `main` load the live dashboard from GitHub Pages (bundled copy as
// the offline fallback). Builds from any other branch, and local builds, open
// their own bundled copy so the APK shows exactly the code it was built from.
val bundledDashboard = System.getenv("GITHUB_REF_NAME") != "main"

android {
    namespace = "io.basdhaweio.weatherterminal"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.basdhaweio.weatherterminal"
        minSdk = 26
        targetSdk = 35
        // CI bumps the version on every build so new APKs install over old ones.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "2.0"
        buildConfigField("boolean", "BUNDLED_DASHBOARD", bundledDashboard.toString())
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    // Committed keystore (standard well-known debug credentials) keeps the
    // signature stable across CI runs so updates don't require an uninstall.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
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
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // Aligns the old kotlin-stdlib-jdk7/8 shims that libraries still pull in
    implementation(platform("org.jetbrains.kotlin:kotlin-bom:2.0.21"))

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.json:json:20240303")
}
