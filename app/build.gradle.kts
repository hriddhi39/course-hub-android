import java.net.URL
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun cfg(key: String, defaultValue: String = ""): String {
    return (System.getenv(key) ?: localProps.getProperty(key) ?: defaultValue)
        .replace("\"", "\\\"")
}

android {
    namespace = "com.coursehub.hriddhi.lms"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.coursehub.hriddhi.lms"
        minSdk = 26
        targetSdk = 35
        versionCode = 25
        versionName = "3.0.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField("String", "SUPABASE_URL", "\"${cfg("SUPABASE_URL", "")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${cfg("SUPABASE_ANON_KEY", "")}\"")
        buildConfigField("String", "API_BASE_URL", "\"${cfg("API_BASE_URL", "https://course-hub-one-opal.vercel.app")}\"")
        buildConfigField("String", "UPDATE_REPO_OWNER", "\"${cfg("UPDATE_REPO_OWNER", "")}\"")
        buildConfigField("String", "UPDATE_REPO_NAME", "\"${cfg("UPDATE_REPO_NAME", "")}\"")
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"${cfg("UPDATE_MANIFEST_URL", "")}\"")
        buildConfigField("boolean", "IS_PLAY_STORE_BUILD", cfg("IS_PLAY_STORE_BUILD", "false").ifBlank { "false" })
    }

    signingConfigs {
        val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH") ?: localProps.getProperty("ANDROID_KEYSTORE_PATH")
        if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD") ?: localProps.getProperty("ANDROID_KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: localProps.getProperty("ANDROID_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: localProps.getProperty("ANDROID_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        debug {
            versionNameSuffix = "-debug"
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let {
                signingConfig = it
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.animation)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime.ktx)

    implementation(libs.coroutines.android)
    implementation(libs.coroutines.play.services)
    implementation(libs.serialization.json)

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.realtime)
    implementation(libs.supabase.storage)
    implementation(libs.ktor.client.okhttp)

    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)

    implementation(libs.coil.compose)
    implementation(libs.security.crypto)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.androidx.test.ext)
}

val fetchPlusJakartaFonts by tasks.registering {
    doLast {
        val fontsDir = file("src/main/assets/fonts")
        fontsDir.mkdirs()
        val base = "https://raw.githubusercontent.com/google/fonts/main/ofl/plusjakartasans/static"
        val weights = listOf(
            "PlusJakartaSans-Regular.ttf",
            "PlusJakartaSans-Medium.ttf",
            "PlusJakartaSans-SemiBold.ttf",
            "PlusJakartaSans-Bold.ttf",
            "PlusJakartaSans-ExtraBold.ttf"
        )
        for (fileName in weights) {
            val outFile = File(fontsDir, fileName)
            if (outFile.exists() && outFile.length() > 10_000L) continue
            runCatching {
                val conn = URL("$base/$fileName").openConnection().apply {
                    connectTimeout = 8_000
                    readTimeout = 15_000
                }
                conn.getInputStream().use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
            }.onFailure {
                if (outFile.exists() && outFile.length() < 10_000L) outFile.delete()
                logger.lifecycle("Plus Jakarta Sans font download skipped ($fileName): ${it.message}")
            }
        }
    }
}

tasks.named("preBuild") {
    dependsOn(fetchPlusJakartaFonts)
}
