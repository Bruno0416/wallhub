plugins {
    id("com.android.application")
    id("dev.flutter.flutter-gradle-plugin")
}

// Release signing contract (scripts/ci/build_apk.sh, docs/release/android-signing.md): when all four
// ANDROID_KEYSTORE_* / ANDROID_KEY_* variables are set the release build is signed with the production
// key. Otherwise it is signed with the local debug key and is NOT distributable.
// `-Preview=true` builds the owner review variant: package suffix `.review`, version suffix
// `-review`, debug-key signature, installable side by side with a future production build.
val signingEnv = listOf("ANDROID_KEYSTORE_PATH", "ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD")
val hasReleaseKey = signingEnv.all { !System.getenv(it).isNullOrEmpty() }
val isReview = (project.findProperty("review") as String?) == "true"

// Product identity comes from project.toml (single source): visible name and the stable
// applicationId. A rename of the product changes only [product] name, never the applicationId.
val projectToml = rootProject.file("../../project.toml").readText()
fun tomlValue(section: String, key: String): String {
    val body = Regex("""(?ms)^\[$section]\s*$(.*?)(?=^\[|\z)""").find(projectToml)?.groupValues?.get(1)
        ?: error("project.toml: missing [$section]")
    return Regex("""(?m)^$key\s*=\s*"([^"]+)"""").find(body)?.groupValues?.get(1)
        ?: error("project.toml: missing $section.$key")
}
val productName = tomlValue("product", "name")
val stableApplicationId = tomlValue("android", "application_id")

android {
    // Code namespace (R class, Kotlin package); independent of the product name and applicationId.
    namespace = "io.github.bruno0416.app"
    compileSdk = 36
    ndkVersion = "28.2.13676358"

    buildFeatures {
        resValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = stableApplicationId
        // app_name names the gallery folder (Pictures/<app_name>); launcher_label is what the launcher shows.
        resValue("string", "app_name", productName)
        resValue("string", "launcher_label", productName)
        minSdk = 29
        targetSdk = 36
        versionCode = flutter.versionCode
        versionName = flutter.versionName
        ndk {
            // ADR-0016: 64-bit ARM for devices, x86_64 for the emulator. No 32-bit ABIs.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        if (hasReleaseKey && !isReview) {
            create("release") {
                storeFile = file(System.getenv("ANDROID_KEYSTORE_PATH"))
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (hasReleaseKey && !isReview) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            if (isReview) {
                applicationIdSuffix = ".review"
                versionNameSuffix = "-review"
                // The review build must be recognisable on the device next to a production install.
                resValue("string", "launcher_label", "$productName Review")
            }
        }
    }

    packaging {
        jniLibs {
            // Keep .so files uncompressed and page-aligned (16 KB page size support).
            useLegacyPackaging = false
            // abiFilters does not reach prebuilt plugin libraries (jni ships armeabi-v7a); drop every
            // 32-bit ABI explicitly so the APK holds arm64-v8a and x86_64 only (ADR-0016).
            excludes += listOf("lib/armeabi-v7a/**", "lib/armeabi/**", "lib/x86/**")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation("androidx.core:core-splashscreen:1.2.0")
}

flutter {
    source = "../.."
}
