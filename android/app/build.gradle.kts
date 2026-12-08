import java.security.SecureRandom
import java.util.Properties
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

// Demo secrets live in android/demo-secrets.properties, which is git-ignored and generated on
// the first build. content/cards.py reads the same card key to sign the printed QR cards.
val secretsFile = rootProject.file("demo-secrets.properties")
val secrets = Properties().apply {
    if (!secretsFile.exists()) {
        fun randomHex(bytes: Int) = ByteArray(bytes).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        secretsFile.writeText(
            "# Generated for the Practice Pal demo. Do not commit.\n" +
                "cardKey=${randomHex(32)}\n" +
                "syncToken=${randomHex(24)}\n" +
                "serverUrl=http://192.168.1.10:8080\n",
        )
        logger.lifecycle("Generated ${secretsFile.path}")
    }
    secretsFile.inputStream().use { load(it) }
}
fun secret(name: String): String = System.getenv("PRACTICEPAL_" + name.uppercase()) ?: secrets.getProperty(name) ?: ""

// Release signing with the demo key from android/keystore.properties (git-ignored; `make demo-keystore`).
val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f ->
    Properties().apply { f.inputStream().use { load(it) } }
}

android {
    namespace = "app.practicepal"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.practicepal.demo"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-demo"
        androidResources.localeFilters += listOf("en", "bn")
        // Low-cost phones are ARM; dropping x86 keeps the native libraries (SQLCipher, ML Kit) small.
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }

        buildConfigField("String", "CARD_KEY", "\"${secret("cardKey")}\"")
        buildConfigField("String", "SYNC_TOKEN", "\"${secret("syncToken")}\"")
        buildConfigField("String", "DEFAULT_SERVER_URL", "\"${secret("serverUrl")}\"")
    }

    signingConfigs {
        if (keystoreProps != null) {
            create("demo") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("demo") ?: signingConfigs.getByName("debug")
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
        // Compress native libraries inside the APK (SQLCipher and ML Kit are large); they are
        // extracted at install. Keeps the download well under 30 MB with both ARM ABIs.
        jniLibs.useLegacyPackaging = true
        resources.excludes += listOf(
            "org/fusesource/jansi/**",
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/INDEX.LIST",
            "/META-INF/io.netty.versions.properties",
            "DebugProbesKt.bin",
        )
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // Optional: point Robolectric at pre-downloaded android-all jars (useful behind rate limits).
            System.getenv("ROBOLECTRIC_DEPS_DIR")?.let { dir ->
                test.systemProperty("robolectric.offline", "true")
                test.systemProperty("robolectric.dependency.dir", dir)
            }
        }
    }
}

ksp {
    arg("room.schemaLocation", projectDir.resolve("schemas").path)
}

// content/ at the repo root is the single source of truth for items. Only the JSON
// the app reads is copied into the APK's assets, under content/.
abstract class CopyContentAssets : DefaultTask() {
    @get:InputFiles abstract val sources: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val target = outputDir.get().asFile.resolve("content")
        target.deleteRecursively()
        target.mkdirs()
        sources.files.forEach { it.copyTo(target.resolve(it.name), overwrite = true) }
    }
}

val copyContentAssets = tasks.register<CopyContentAssets>("copyContentAssets") {
    val contentDir = rootProject.projectDir.resolve("../content")
    sources.from(contentDir.resolve("items.json"), contentDir.resolve("bkt_params.json"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyContentAssets, CopyContentAssets::outputDir)
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":engine"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher)
    implementation(libs.androidx.sqlite)

    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.mlkit.barcode)
    implementation(libs.zxing.core)

    implementation(libs.play.services.nearby)
    implementation(libs.ktor.server.cio)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
