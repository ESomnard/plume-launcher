import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Clé de signature : variables d'environnement (CI) ou ~/.android/plume-release.properties (local).
// Jamais dans le dépôt. Sans clé, on retombe sur la clé de debug.
val signing = Properties().apply {
    val f = file("${System.getProperty("user.home")}/.android/plume-release.properties")
    if (f.exists()) f.inputStream().use { load(it) }
    System.getenv("PLUME_KEYSTORE")?.let { setProperty("storeFile", it) }
    System.getenv("PLUME_KEYSTORE_PASSWORD")?.let { setProperty("storePassword", it); setProperty("keyPassword", it) }
    System.getenv("PLUME_KEY_ALIAS")?.let { setProperty("keyAlias", it) }
}
val hasReleaseKey = signing.getProperty("storeFile")?.let { file(it).exists() } == true

android {
    namespace = "com.plume.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.plume.launcher"
        minSdk = 26
        targetSdk = 36
        // En CI, chaque build a un numéro plus grand : le téléphone accepte la mise à jour.
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.0.$build"
    }

    signingConfigs {
        if (hasReleaseKey) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias", "plume")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            // R8 retire le code et les ressources inutilisés (la bibliothèque Claude est énorme) et accélère le reste.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (hasReleaseKey) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging {
        resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/*.kotlin_module", "META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/native-image/**")
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Chat de design : SDK officiel Claude (Anthropic).
    implementation("com.anthropic:anthropic-java:3.14.0")

    testImplementation("junit:junit:4.13.2")
    // Le vrai org.json (sur l'ordinateur, celui d'Android est vide) pour tester les sauvegardes.
    testImplementation("org.json:json:20250517")
}
