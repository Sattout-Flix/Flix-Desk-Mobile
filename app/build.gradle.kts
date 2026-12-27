plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The one place where the version stands: tools/release.js writes it. Its number for Android follows from it.
val version = "0.10.0"
// Another place can be named to try updates out: -Pflix.releases=http://10.0.2.2:8123
val releases = providers.gradleProperty("flix.releases").getOrElse("https://github.com/Sattout-Flix/Flix-Desk-Mobile/releases")

android {
    namespace = "com.flix.deskmobile"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.flix.deskmobile"
        minSdk = 31
        targetSdk = 37
        versionCode = version.split(".").fold(0) { all, part -> all * 100 + part.toInt() }
        versionName = version
        buildConfigField("String", "RELEASES", "\"$releases\"")
        manifestPlaceholders["cleartext"] = releases.startsWith("http://")
    }
    buildTypes {
        // What goes on the phone: smaller, quicker and lighter on the battery. It is signed like the one for trying things
        // out, so either can be installed over the other and the settings stay.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
            ndk { abiFilters += "arm64-v8a" }
        }
        // The same for the emulator.
        create("emulator") {
            initWith(getByName("release"))
            ndk { abiFilters.clear(); abiFilters += "x86_64" }
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core:1.20.0")
}
