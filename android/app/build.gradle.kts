import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Product identity and version come from project.toml (single source). A rename of the product
// changes only [product] name, never the applicationId or the code namespace (ADR-0023).
val projectToml = rootProject.file("../project.toml").readText()
fun tomlValue(section: String, key: String): String {
    val body = Regex("""(?ms)^\[$section]\s*$(.*?)(?=^\[|\z)""").find(projectToml)?.groupValues?.get(1)
        ?: error("project.toml: missing [$section]")
    return Regex("""(?m)^$key\s*=\s*"([^"]+)"""").find(body)?.groupValues?.get(1)
        ?: error("project.toml: missing $section.$key")
}
val productName = tomlValue("product", "name")
val stableApplicationId = tomlValue("android", "application_id")

/** Like [tomlValue] but an empty string is a valid value (`key = ""`). */
fun tomlOptional(section: String, key: String): String {
    val body = Regex("""(?ms)^\[$section]\s*$(.*?)(?=^\[|\z)""").find(projectToml)?.groupValues?.get(1)
        ?: error("project.toml: missing [$section]")
    return Regex("""(?m)^$key\s*=\s*"([^"]*)"""").find(body)?.groupValues?.get(1)
        ?: error("project.toml: missing $section.$key")
}
fun tomlBool(section: String, key: String): Boolean {
    val body = Regex("""(?ms)^\[$section]\s*$(.*?)(?=^\[|\z)""").find(projectToml)?.groupValues?.get(1)
        ?: error("project.toml: missing [$section]")
    return when (Regex("""(?m)^$key\s*=\s*(true|false)\s*$""").find(body)?.groupValues?.get(1)) {
        "true" -> true
        "false" -> false
        else -> error("project.toml: $section.$key must be true or false")
    }
}

// DeviantArt OAuth gates (docs/providers/deviantart.md, ADR-0027). Public client: no secret
// exists. Content (provider in the drawer, Explore, Search, downloads) needs a client id AND the
// licence gate. `account_testing` exposes only the account sign-in, and only in debug and review
// builds: the release build type ignores it (see buildTypes).
val deviantartClientId = tomlOptional("deviantart", "client_id").trim()
val deviantartRedirectUri = tomlOptional("deviantart", "redirect_uri")
val deviantartGateOpen = tomlBool("deviantart", "licence_gate_open")
val deviantartAccountTesting = tomlBool("deviantart", "account_testing")
// Private-use URI scheme (RFC 8252 section 7.1): the reverse-domain stable application id.
val deviantartRedirectScheme = deviantartRedirectUri.substringBefore(':')
val deviantartRedirectPath = deviantartRedirectUri.substringAfter(':')
if (deviantartRedirectScheme != stableApplicationId || !deviantartRedirectPath.startsWith("/") ||
    deviantartRedirectPath.startsWith("//") || deviantartRedirectUri.contains('?') || deviantartRedirectUri.contains('#')
) {
    error("project.toml: deviantart.redirect_uri must be \"$stableApplicationId:/<path>\"")
}
if (!Regex("^[A-Za-z0-9]*$").matches(deviantartClientId)) {
    error("project.toml: deviantart.client_id must be the alphanumeric client id (never a secret)")
}

// Release signing contract (docs/release/android-signing.md): when all four ANDROID_KEYSTORE_* /
// ANDROID_KEY_* variables are set the release build uses the production key. Otherwise it is signed
// with the local debug key and is NOT distributable. `-Preview=true` builds the owner validation
// variant: package suffix `.review` and debug-key signature (so it upgrades the owner's install),
// but otherwise identical to a production release: clean version name, no test tools.
// `-Punsigned=true` builds the production release with no signature at all (app-release-unsigned.apk):
// the artifact handed to a future signing step; it cannot be installed as is.
val signingEnv = listOf("ANDROID_KEYSTORE_PATH", "ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD")
val hasReleaseKey = signingEnv.all { !System.getenv(it).isNullOrEmpty() }
val isReview = (project.findProperty("review") as String?) == "true"
val isUnsigned = (project.findProperty("unsigned") as String?) == "true"
if (isReview && isUnsigned) error("-Preview=true and -Punsigned=true exclude each other")
// `-PskipNative=true` builds the Kotlin side without compiling Rust (UI-only iteration, unit tests).
val skipNative = (project.findProperty("skipNative") as String?) == "true"

val pinnedNdkVersion = "28.2.13676358"
val rustAbis = mapOf(
    "arm64-v8a" to "aarch64-linux-android",
    "x86_64" to "x86_64-linux-android",
)
// Name of the JNI cdylib produced by rust/crates/engine_jni.
val nativeLibName = "engine_jni"

/** Compiles the Rust JNI library for every ABI with the pinned NDK (no cargo-ndk needed). */
abstract class BuildRustTask : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Input abstract val release: Property<Boolean>
    @get:Input abstract val ndkDir: Property<String>
    @get:Input abstract val abis: MapProperty<String, String>
    @get:Input abstract val hostTag: Property<String>
    @get:Input abstract val libName: Property<String>
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Internal abstract val rustDir: DirectoryProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val llvm = File(ndkDir.get(), "toolchains/llvm/prebuilt/${hostTag.get()}/bin")
        if (!llvm.isDirectory) {
            throw GradleException("NDK not found at ${ndkDir.get()} (missing $llvm). Install it with sdkmanager or set ANDROID_NDK_HOME.")
        }
        val profile = if (release.get()) "release" else "debug"
        val home = System.getProperty("user.home")
        val targetDir = File(rustDir.get().asFile, "target")
        outputDir.get().asFile.deleteRecursively()
        abis.get().forEach { (abi, triple) ->
            val cc = File(llvm, triple + "29-clang").path
            val envTriple = triple.replace('-', '_')
            exec.exec {
                workingDir = rustDir.get().asFile
                environment("PATH", "$home/.cargo/bin:" + System.getenv("PATH"))
                environment("CC_$envTriple", cc)
                environment("CXX_$envTriple", "$cc++")
                environment("AR_$envTriple", File(llvm, "llvm-ar").path)
                environment("CARGO_TARGET_${envTriple.uppercase()}_LINKER", cc)
                // 16 KB page alignment for Android 15+ devices (NDK r28 also defaults to it).
                environment("CARGO_TARGET_${envTriple.uppercase()}_RUSTFLAGS", "-C link-arg=-Wl,-z,max-page-size=16384")
                val cmd = mutableListOf("cargo", "build", "--locked", "-p", libName.get(), "--target", triple)
                if (release.get()) cmd += "--release"
                commandLine(cmd)
            }
            val so = File(targetDir, "$triple/$profile/lib${libName.get()}.so")
            so.copyTo(File(outputDir.get().asFile, "$abi/lib${libName.get()}.so"), overwrite = true)
        }
    }
}

val sdkDir: String = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.map { text -> text.lineSequence().firstOrNull { it.startsWith("sdk.dir=") }?.substringAfter("=") }
    .orElse(providers.environmentVariable("ANDROID_HOME"))
    .orElse(providers.environmentVariable("ANDROID_SDK_ROOT"))
    .orNull ?: error("Set sdk.dir in android/local.properties or ANDROID_HOME.")
val ndkDirPath: String = providers.environmentVariable("ANDROID_NDK_HOME").orNull ?: "$sdkDir/ndk/$pinnedNdkVersion"
val hostTagName = when {
    System.getProperty("os.name").startsWith("Mac") -> "darwin-x86_64"
    System.getProperty("os.name").startsWith("Linux") -> "linux-x86_64"
    else -> error("Unsupported NDK host (Linux and macOS only).")
}

fun registerRustTask(name: String, isRelease: Boolean) = tasks.register<BuildRustTask>(name) {
    group = "build"
    description = "Builds lib$nativeLibName.so (${if (isRelease) "release" else "debug"}) for ${rustAbis.keys.joinToString()}."
    release.set(isRelease)
    ndkDir.set(ndkDirPath)
    abis.set(rustAbis)
    hostTag.set(hostTagName)
    libName.set(nativeLibName)
    rustDir.set(rootProject.layout.projectDirectory.dir("../rust"))
    sources.from(rootProject.fileTree("../rust") { exclude("target/**") })
    outputDir.set(layout.buildDirectory.dir("rustJni/${if (isRelease) "release" else "debug"}"))
}
val buildRustDebug = registerRustTask("buildRustDebug", false)
val buildRustRelease = registerRustTask("buildRustRelease", true)

/**
 * Copies android/licenses (the generated inventory and its texts) into a generated asset folder,
 * served as "licenses/..." by the About screens. Registered through the variant API below: AGP 9
 * ignores a FileCollection passed to the legacy `assets.srcDir`, which left the texts out of the APK.
 */
abstract class LicenceAssetsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val source: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun copy() {
        files.sync {
            from(source) { into("licenses") }
            into(output)
        }
    }
}

val licenceAssets = tasks.register<LicenceAssetsTask>("licenceAssets") {
    source.set(rootProject.layout.projectDirectory.dir("licenses"))
}

android {
    // Code namespace (R class, Kotlin package); independent of the product name and applicationId.
    namespace = "io.github.bruno0416.app"
    compileSdk = 37
    ndkVersion = pinnedNdkVersion

    defaultConfig {
        applicationId = stableApplicationId
        minSdk = 29
        targetSdk = 36
        versionCode = tomlValue("android", "version_code").toInt()
        versionName = tomlValue("android", "version_name")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += rustAbis.keys }
        // Visible label and gallery folder come from the product name (not a technical identifier).
        resValue("string", "app_name", productName)
        buildConfigField("String", "PRODUCT_NAME", "\"$productName\"")
        // Public source repository shown in About; empty hides the row (project.toml [product]).
        buildConfigField("String", "SOURCE_URL", "\"${tomlOptional("product", "source_url")}\"")
        buildConfigField("String", "DEVIANTART_CLIENT_ID", "\"$deviantartClientId\"")
        buildConfigField("String", "DEVIANTART_REDIRECT_URI", "\"$deviantartRedirectUri\"")
        buildConfigField("boolean", "DEVIANTART_LICENCE_GATE_OPEN", deviantartGateOpen.toString())
        // Account testing: debug builds only (set per build type below).
        buildConfigField("boolean", "DEVIANTART_ACCOUNT_TESTING", "false")
        manifestPlaceholders["deviantartRedirectScheme"] = deviantartRedirectScheme
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    androidResources { generateLocaleConfig = true }
    packaging { jniLibs { useLegacyPackaging = false } }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(System.getenv("ANDROID_KEYSTORE_PATH"))
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            buildConfigField("boolean", "DEVIANTART_ACCOUNT_TESTING", deviantartAccountTesting.toString())
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = when {
                isUnsigned -> null
                hasReleaseKey && !isReview -> signingConfigs.getByName("release")
                else -> signingConfigs.getByName("debug")
            }
            if (isReview) {
                applicationIdSuffix = ".review"
            }
            // Never in a release build (production or validation), whatever project.toml says.
            buildConfigField("boolean", "DEVIANTART_ACCOUNT_TESTING", "false")
        }
    }

    sourceSets {
        getByName("debug").jniLibs.directories.add(layout.buildDirectory.dir("rustJni/debug").get().asFile.path)
        getByName("release").jniLibs.directories.add(layout.buildDirectory.dir("rustJni/release").get().asFile.path)
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Golden fixtures written by the Rust test `engine_jni/tests/fixtures.rs`; the contract
        // test decodes and re-encodes each one (read as plain files via a system property).
        unitTests.all { test ->
            val fixtures = rootProject.layout.projectDirectory.dir("../rust/crates/engine_jni/tests/fixtures")
            test.inputs.dir(fixtures)
            test.systemProperty("contract.fixtures.dir", fixtures.asFile.absolutePath)
        }
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

if (!skipNative) {
    tasks.matching { it.name == "mergeDebugJniLibFolders" }.configureEach { dependsOn(buildRustDebug) }
    tasks.matching { it.name == "mergeReleaseJniLibFolders" }.configureEach { dependsOn(buildRustRelease) }
}

// The OAuth redirect activity exists only in variants where a sign-in can exist: the DeviantArt
// content gate open with a client id (any build), or account testing in debug builds. Elsewhere
// (every release-type build while DeviantArt is paused) an overlay manifest removes it, so the
// APK declares no browsable OAuth entry point at all.
androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(licenceAssets, LicenceAssetsTask::output)
        val signInPossible = deviantartClientId.isNotEmpty() &&
            (deviantartGateOpen || (variant.buildType == "debug" && deviantartAccountTesting))
        if (!signInPossible) {
            variant.sources.manifests.addStaticManifestFile("manifests/oauth-redirect-removed.xml")
        }
    }
}

dependencies {
    implementation(libs.fluent.icons)
    implementation(libs.motion)

    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.savedstate)
    implementation(libs.lifecycle.process)
    implementation(libs.browser)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.coil.compose)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.telephoto.zoomable.image.coil3)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
}
