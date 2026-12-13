import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// The CI passes -PrepoUrl=https://github.com/<owner>/<repo> so About can link to the right repository.
val repoUrl: String = (project.findProperty("repoUrl") as String?) ?: "https://github.com"

// Optional stable signing (CI secrets). Without them debug builds use the ephemeral debug key.
val ciKeystore: String? = System.getenv("ARCV_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "app.arcv.files"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.arcv.files"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "REPO_URL", "\"$repoUrl\"")
    }

    signingConfigs {
        if (ciKeystore != null) {
            create("ci") {
                storeFile = file(ciKeystore)
                storePassword = System.getenv("ARCV_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ARCV_KEY_ALIAS")
                keyPassword = System.getenv("ARCV_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (ciKeystore != null) signingConfig = signingConfigs.getByName("ci")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The APK people install is this one: R8 + not debuggable is far smoother than a debug build.
            signingConfig = signingConfigs.getByName(if (ciKeystore != null) "ci" else "debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
                "META-INF/INDEX.LIST", "META-INF/versions/**", "**/module-info.class",
            )
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    // Archive engine (pure Java, no NDK). See docs/ARCHIVE_SUPPORT_MATRIX.md
    implementation(libs.commons.compress)
    implementation(libs.zip4j)
    implementation(libs.xz)

    testImplementation(libs.junit)
}
