import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.LocalState
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject
import java.security.MessageDigest
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// App version with one decimal place. CI passes the next number (-PappVersion=1.1);
// local builds default to 1.0.
val appVersion = (findProperty("appVersion") as String?) ?: "1.0"
require(Regex("""\d+\.\d""").matches(appVersion)) { "appVersion must look like 1.0, got $appVersion" }
val appVersionCode = (findProperty("appVersionCode") as String?)?.toIntOrNull()
    ?: appVersion.split(".").let { (major, minor) -> major.toInt() * 10 + minor.toInt() }
val appVersionSuffix = (findProperty("appVersionSuffix") as String?) ?: ""

android {
    namespace = "com.mradio.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    ndkVersion = "28.2.13676358"
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all {
        System.getenv("MRADIO_PCM_HOST_LIBS")?.let { nativeDir ->
            it.systemProperty("java.library.path", nativeDir)
            it.systemProperty("mradio.requireNativePcm", "true")
            it.testLogging.showStandardStreams = true
        }
    }

    defaultConfig {
        applicationId = "com.mradio.app"
        minSdk = 26
        targetSdk = 37
        // One decimal place: 1.0, 1.1 … 1.9, 2.0. versionCode 1.4 -> 14 (always goes up).
        versionName = appVersion + appVersionSuffix
        versionCode = appVersionCode
    }


    buildTypes {
        getByName("debug") { versionNameSuffix = "-debug" }
        getByName("release") {
            // R8 removes unused code (most of Compose and the icon set) and resources.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Left unsigned here: CI signs it with the private key (see .github/workflows/build.yml).
        }
    }

    // Preserve notices for compiler-builtins and Rust core.
    sourceSets.getByName("main").assets.srcDir(rootProject.file("licenses"))

    // Compile the optional shared-updater adapter only in explicit integration builds.
    sourceSets.getByName("main").java {
        if (providers.gradleProperty("useSharedUpdater").orNull == "true") {
            srcDir("src/sharedUpdater/java")
        }
    }

    sourceSets.getByName("main").java {
        if (providers.gradleProperty("useSharedTheme").orNull == "true") {
            srcDir("src/sharedTheme/java")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Pin only the exact independently verified published AAR.
val networkCoreVersion = "0.1.0-exp-504f687a4a62"
val networkCoreChecksum = "e2e1f938e16e81935f5ccb5c806e668531d63beed0df3abc8ba0ce0b1539f66a"

// Exact public experimental dashboard artifact independently verified before adoption.
val themeVersion = "0.1.0-exp-bbf520932885"
val themeChecksum = "dcb9757972cdc9c35683446157456371b9269a3ceb307e1c4f830e2b3878b812"
dependencies {
    implementation("dev.n2k02:networkcore:$networkCoreVersion")
    // Off by default until the private package and CI read-only credentials are ready.
    implementation("dev.n2k02:updater:0.1.0-exp-3de2e7f2c331") { version { strictly("0.1.0-exp-3de2e7f2c331") } } // Live updater controller and UI
    implementation("dev.n2k02:theme:$themeVersion") { version { strictly(themeVersion) } } // Live Material 3 Expressive theme
    // Material 3 Expressive (MaterialExpressiveTheme, expressive shapes/motion/components)
    implementation("androidx.compose.material3:material3:1.6.0-alpha03")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.1")

    // Playback + MediaSession (notification, lock screen, Bluetooth, Android Auto)
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1") // framework RemoteViews configuration tests only
    testImplementation("org.json:json:20261213") // real JSON implementation for JVM migration tests

    // Station logos (memory + disk cache)
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
}

 
// Shared updater compatibility contract: every Android build must use a pinned
// dev.n2k02:updater version >= 0.1.19, or the exact owner-approved experimental artifact below.
val verifySharedUpdaterVersion = tasks.register("verifySharedUpdaterVersion") {
    group = "verification"
    description = "Reject missing, dynamic, or outdated shared Android updater dependencies"
    doLast {
        val updaterDependencies = configurations
            .filter { it.name == "implementation" || it.name == "api" || it.name.endsWith("Implementation") }
            .flatMap { it.dependencies }
            .filter { it.group == "dev.n2k02" && it.name == "updater" }
        check(updaterDependencies.isNotEmpty()) {
            "Missing dev.n2k02:updater dependency. Require the exact verified experiment or a pinned stable version >= 0.1.19."
        }
        updaterDependencies.forEach { dependency ->
            val version = dependency.version ?: error("dev.n2k02:updater must use the exact verified experiment or a pinned stable version >= 0.1.19")
            // This immutable prerelease is based on the compact 0.1.54 line.
            if (version == "0.1.0-exp-3de2e7f2c331") return@forEach
            val segments = version.split('.').map { it.toIntOrNull() }
            check(segments.size >= 3 && segments.all { it != null }) {
                "dev.n2k02:updater:$version is not a pinned numeric release version."
            }
            val different = segments.filterNotNull().zip(listOf(0, 1, 19))
                .firstOrNull { (actual, minimum) -> actual != minimum }
            check(different == null || different.first > different.second) {
                "dev.n2k02:updater:$version is outdated; require >= 0.1.19."
            }
        }
    }
}
// preBuild precedes both release and debug APK builds; check covers verification.
tasks.matching { it.name == "preBuild" || it.name == "check" }.configureEach {
    dependsOn(verifySharedUpdaterVersion)
}

// Check the *resolved* Material 3 implementation, not just the requested dependency.
val verifyComposeMaterial3RuntimeAbi = tasks.register("verifyComposeMaterial3RuntimeAbi") {
    group = "verification"
    description = "Check resolved Material 3 ABI and published shared pins on compile/runtime classpaths"
    doLast {
        val expected = "1.6.0-alpha03"
        listOf("debugCompileClasspath", "debugRuntimeClasspath", "releaseCompileClasspath", "releaseRuntimeClasspath").forEach { name ->
            val resolved = configurations.getByName(name).incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }
            val modules = resolved.filter { it.group == "androidx.compose.material3" && it.name in setOf("material3", "material3-android") }
            check(modules.isNotEmpty() && modules.all { it.version == expected }) {
                "$name resolves Material 3 $modules, expected $expected (runtime ABI mismatch)"
            }
            check(resolved.none { it.group == "dev.n2k02" && it.name == "networkcore-updater" }) { "$name must retain full NetworkCore for live buffering" }
            check(resolved.none { it.group == "dev.rikka.shizuku" }) { "$name must exclude obsolete privileged updater code" }
            if (name.endsWith("RuntimeClasspath")) {
                val graph = configurations.getByName(name).incoming.resolutionResult
                val edges = graph.allDependencies.filterIsInstance<org.gradle.api.artifacts.result.ResolvedDependencyResult>()
                    .filter { it.from.moduleVersion?.let { m -> m.group == "dev.n2k02" && m.name == "updater" } == true }
                    .filter { (it.requested as? org.gradle.api.artifacts.component.ModuleComponentSelector)?.let { req ->
                        req.group == "dev.n2k02" && req.module == "networkcore"
                    } == true }
                check(edges.isNotEmpty() && edges.all { edge ->
                    val req = edge.requested as org.gradle.api.artifacts.component.ModuleComponentSelector
                    req.version == networkCoreVersion && edge.selected.moduleVersion?.let { m ->
                        m.group == "dev.n2k02" && m.name == "networkcore" && m.version == networkCoreVersion
                    } == true
                }) { "$name must retain updater's exact published full core edge" }
            }
            mapOf("theme" to themeVersion, "updater" to "0.1.0-exp-3de2e7f2c331", "networkcore" to networkCoreVersion).forEach { (artifact, version) ->
                val actual = resolved.filter { it.group == "dev.n2k02" && it.name == artifact }
                check(actual.isNotEmpty() && actual.all { it.version == version }) {
                    "$name resolves dev.n2k02:$artifact $actual, expected $version"
                }
                logger.lifecycle("$name resolved dev.n2k02:$artifact:$version")
            }
        }
    }
}
tasks.matching { it.name == "preBuild" || it.name == "check" }.configureEach {
    dependsOn(verifyComposeMaterial3RuntimeAbi)
}

val verifyNetworkCoreArtifact = tasks.register("verifyNetworkCoreArtifact") {
    group = "verification"
    description = "Verify published NetworkCore AAR and all previously supported Android ABIs"
    doLast {
        check(Regex("[0-9]+\\.[0-9]+\\.[0-9]+-exp-[a-f0-9]{12}").matches(networkCoreVersion))
        check(Regex("[a-f0-9]{64}").matches(networkCoreChecksum))
        val dep = project.dependencies.create("dev.n2k02:networkcore:$networkCoreVersion@aar")
        val original = project.configurations.detachedConfiguration(dep).apply { isTransitive = false }.singleFile
        val digest = MessageDigest.getInstance("SHA-256")
        original.inputStream().buffered().use { input ->
            val buffer = ByteArray(16_384)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n > 0) digest.update(buffer, 0, n)
            }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
        check(sha == networkCoreChecksum) { "NetworkCore AAR digest mismatch" }
        // Existing app was ABI-neutral; fail rather than exclude 32-bit devices.
        ZipFile(original).use { aar ->
            for (abi in listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")) {
                val entry = aar.getEntry("jni/$abi/libn2k02_network_jni.so")
                check(entry != null && entry.size > 0) { "NetworkCore AAR missing $abi JNI support" }
            }
        }
    }
}
tasks.matching { it.name == "preBuild" || it.name == "check" }.configureEach {
    dependsOn(verifyNetworkCoreArtifact)
}

// Verify the immutable updater AAR before any APK build. NetworkCore is also
// independently checksum-verified by verifyNetworkCoreArtifact.
val verifyExperimentalUpdaterArtifact = tasks.register("verifyExperimentalUpdaterArtifact") {
    group = "verification"
    doLast {
        val expected = mapOf(
            "updater:0.1.0-exp-3de2e7f2c331" to "e43e422e92539bf870eb2dd0bd4e2c20a121e082e5e4bb79f49e06c5e6b4451f"
        )
        expected.forEach { (coordinate, checksum) ->
            val dependency = project.dependencies.create("dev.n2k02:$coordinate@aar")
            val artifact = project.configurations.detachedConfiguration(dependency).apply { isTransitive = false }.singleFile
            val digest = MessageDigest.getInstance("SHA-256")
            artifact.inputStream().use { stream ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (count > 0) digest.update(buffer, 0, count)
                }
            }
            check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == checksum) {
                "Shared package checksum mismatch: $coordinate"
            }
            ZipFile(artifact).use { aar ->
                for (abi in listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")) {
                    val entry = aar.getEntry("jni/$abi/libn2k02_updater_metadata.so")
                    check(entry == null) { "Obsolete updater native metadata scanner present: $abi" }
                }
            }
            logger.lifecycle("Verified dev.n2k02:$coordinate AAR SHA-256 and obsolete JNI absence")
        }
    }
}
tasks.matching { it.name == "preBuild" || it.name == "check" }.configureEach {
    dependsOn(verifyExperimentalUpdaterArtifact)
}

// Compile all Android ABIs into each variant's generated source directory.
// AGP 9+ disallows Provider values in AndroidSourceSet: the Variant API wires
// the typed task output directly to native packaging (and Studio's generated
// read-only source view). Separate Cargo targets avoid cross-variant races.
abstract class BuildRustPcmTask : DefaultTask() {
    @get:Internal abstract val sourceRoot: DirectoryProperty
    @get:Internal abstract val sdkRoot: DirectoryProperty
    @get:LocalState abstract val cargoTarget: DirectoryProperty
    @get:OutputDirectory abstract val jniOutput: DirectoryProperty
    @get:Inject abstract val execOperations: ExecOperations

    @TaskAction
    fun compileNative() {
        val python = if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"
        execOperations.exec {
            commandLine(python, sourceRoot.file("build.py").get().asFile.absolutePath,
                "--android-sdk", sdkRoot.get().asFile.absolutePath,
                "--output", jniOutput.get().asFile.absolutePath,
                "--target-dir", cargoTarget.get().asFile.absolutePath)
        }.assertNormalExitValue()
    }
}
val rustPcmRoot = rootProject.layout.projectDirectory.dir("native/pcm")
val sdkDir = androidComponents.sdkComponents.sdkDirectory
androidComponents.onVariants { variant ->
    val variantName = variant.name
    val task = tasks.register<BuildRustPcmTask>("build${variantName.replaceFirstChar { it.uppercaseChar() }}RustPcm") {
        group = "build"
        description = "Build pinned Rust PCM for ${variantName}'s four Android ABIs"
        sourceRoot.set(rustPcmRoot)
        sdkRoot.set(sdkDir)
        cargoTarget.set(layout.buildDirectory.dir("rustPcmTarget/${variantName}"))
        jniOutput.set(layout.buildDirectory.dir("generated/rustPcm/${variantName}/jniLibs"))
        inputs.files(fileTree(rustPcmRoot) {
            include("src/**", "Cargo.toml", "Cargo.lock", "rust-toolchain.toml", "bridge.c", "build.py")
        })
    }
    requireNotNull(variant.sources.jniLibs).addGeneratedSourceDirectory(task, BuildRustPcmTask::jniOutput)
}

// Verify the immutable dashboard AAR independently of platform transforms; the
// existing resolved ABI guard checks this exact selected version on all four classpaths.
val verifyDashboardThemeArtifact = tasks.register("verifyDashboardThemeArtifact") {
    group = "verification"
    doLast {
        val dep = dependencies.create("dev.n2k02:theme:$themeVersion@aar")
        val original = configurations.detachedConfiguration(dep).apply { isTransitive = false }.singleFile
        val digest = MessageDigest.getInstance("SHA-256")
        original.inputStream().use { input ->
            val buf = ByteArray(65536)
            while (true) { val n = input.read(buf); if (n < 0) break; digest.update(buf, 0, n) }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
        check(sha == themeChecksum) { "Dashboard Theme AAR checksum mismatch" }
        for (name in listOf("debugCompileClasspath", "debugRuntimeClasspath", "releaseCompileClasspath", "releaseRuntimeClasspath")) {
            val resolved = configurations.getByName(name).incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }.filter { it.group == "dev.n2k02" && it.name == "theme" }.map { it.version }.distinct()
            check(resolved == listOf(themeVersion)) { "$name must resolve exact verified Theme version: $resolved" }
        }
    }
}
tasks.matching { it.name == "preBuild" || it.name == "check" }.configureEach {
    dependsOn(verifyDashboardThemeArtifact)
}
