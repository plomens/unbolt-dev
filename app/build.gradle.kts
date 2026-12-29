import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Family release key: the whole suite is signed with CN=PolyQon so PolyQon's theme
// provider answers us. Resolve it in order: UNBOLT_KEYSTORE, keystore.properties,
// then the vault copy on removable media.
val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.unbolt.dev"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.unbolt.dev"
        minSdk = 34
        targetSdk = 35
        // Her 1.2.0 base is the feature-complete app; the version has to stay above the
        // parked 1.2.11 tree (vc131) so the suite never treats it as a downgrade.
        versionCode = 160
        versionName = "1.2.40"

        ndk {
            // Two phone ABIs only: the QMG encoder is compiled per ABI, and building
            // x86 here would double the build time for a binary no phone loads.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        // Native QMG encoder (MIT qmgcore): the boot-animation tab writes Samsung
        // .qmg files itself instead of shelling out to a desktop tool. Release keeps
        // the phone ABIs only (see the per-build-type ndk blocks below).
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=none")
                cFlags += listOf("-O2")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        create("release") {
            val candidates = listOfNotNull(
                System.getenv("UNBOLT_KEYSTORE"),
                keystoreProperties.getProperty("storeFile"),
                "keystore.properties",
            ).map { file(it) }
            val key = candidates.firstOrNull { it.exists() }
            if (key == null) {
                logger.warn("Release keystore not found. Tried: " + candidates.joinToString())
            } else {
                keyAlias = keystoreProperties.getProperty("keyAlias")
                // v3 lets the key be rotated later without every user reinstalling;
                // today every APK was v2-only (v4 is install-session only, not shipped).
                enableV3Signing = true
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeFile = key
                storePassword = keystoreProperties.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".local"
            versionNameSuffix = "-local"
            ndk {
                // Emulator matrix only: `-Pemu` adds x86_64 so the x86_64 AVDs can run
                // the app. Release stays phone-only (see abiFilters in defaultConfig).
                if (project.hasProperty("emu")) abiFilters += listOf("x86_64")
            }
        }
        release {
            // The launcher icon must stay the exact desktop icon bytes: no PNG
            // crunching.
            isCrunchPngs = false
            ndk {
                // Emulator ABIs stay in debug builds; release ships phone ABIs only.
                // Dev was the one app still packing x86/x86_64 into the release APK
                // (measured 2026-12-11), which is dead weight for phone downloads.
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
            // R8 on: the icon pack alone is 20 MB unshrunk. Verified on device by
            // opening every tab plus a widget repaint after the first shrunk build.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        // Debug-only surfaces are guarded by BuildConfig.DEBUG, so release builds
        // cannot show them (and R8 strips the guarded branches entirely).
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
}
