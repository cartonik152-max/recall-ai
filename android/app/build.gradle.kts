import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

/** Backend URL. Set recall.apiBaseUrl in local.properties, a Gradle property or RECALL_API_BASE_URL. Empty = AI not configured. */
val apiBaseUrl: String = localProps.getProperty("recall.apiBaseUrl")
    ?: providers.gradleProperty("recall.apiBaseUrl").orNull
    ?: System.getenv("RECALL_API_BASE_URL")
    ?: ""

// Sign-in (Firebase Auth) is on only when app/google-services.json exists (your Firebase project; kept out of git).
// Without it the app runs as before, with no accounts.
val hasFirebase = file("google-services.json").exists()
if (hasFirebase) apply(plugin = "com.google.gms.google-services")

// Release signing comes from environment variables only (CI secrets or your shell). Never commit keys.
val signingStore: String? = System.getenv("RECALL_KEYSTORE_PATH")
val hasReleaseSigning = signingStore != null && file(signingStore).exists()

android {
    namespace = "com.recallai.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.recallai.study"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "0.3.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrl.trimEnd('/')}\"")
        buildConfigField("boolean", "AUTH_ENABLED", hasFirebase.toString())
        buildConfigField("String", "TERMS_VERSION", "\"2026-12-15\"")
        // Free 5-minute video lesson. Off: Simli minutes cost money. Turn on together with VIDEO_TRIAL_DAILY_CAP on the server.
        buildConfigField("boolean", "VIDEO_TRIAL", (providers.gradleProperty("recall.videoTrial").orNull == "true").toString())
        // AdMob (not secrets). Debug builds use Google's official TEST ad unit so no real ads are clicked by accident.
        manifestPlaceholders["admobAppId"] = "ca-app-pub-3788270008299237~7973346324"
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3788270008299237/6991437148\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(signingStore!!)
                storePassword = System.getenv("RECALL_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RECALL_KEY_ALIAS")
                keyPassword = System.getenv("RECALL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        generateLocaleConfig = true
    }

    lint {
        textReport = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*")
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.coroutines.android)
    implementation(libs.billing.ktx)
    implementation(libs.mlkit.text)
    implementation(libs.androidx.webkit)
    implementation(libs.glance.appwidget)
    implementation(libs.play.ads)
    implementation(libs.ump)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    implementation(libs.coroutines.play.services)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    // Screenshot tour on an emulator (.github/workflows/screenshots.yml)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
    androidTestImplementation(libs.androidx.test.ext)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.uiautomator)

    testImplementation(libs.junit4)
    testImplementation(kotlin("test"))
}
