plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Sin este archivo la app compila y funciona, pero no recibe avisos cerrada.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

android {
    namespace = "pe.miradar.vecinal"
    compileSdk = 36

    defaultConfig {
        applicationId = "pe.miradar.vecinal"
        minSdk = 26
        targetSdk = 36
        // Sube solo con cada compilación, para poder instalar encima.
        versionCode = providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toInt() ?: 1
        versionName = "1.0-piloto"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField(
            "String",
            "API_URL",
            "\"${providers.gradleProperty("apiUrl").getOrElse("https://radarvecinal.onrender.com")}\"",
        )
    }

    signingConfigs {
        // Firma SOLO del piloto: está en un repositorio público. Permite que
        // cada APK de prueba se instale sobre el anterior. Para Google Play hay
        // que crear otra y guardarla como secreto.
        create("piloto") {
            storeFile = file("piloto.keystore")
            storePassword = "radarvecinal"
            keyAlias = "piloto"
            keyPassword = "radarvecinal"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs["piloto"]
        }
        release {
            signingConfig = signingConfigs["piloto"]
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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

    lint {
        abortOnError = true
        // Las versiones se suben a propósito, no por aviso.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.work)
    implementation(libs.androidx.exif)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.play)
    implementation(libs.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.play.location)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.maplibre)

    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.rules)
    debugImplementation(libs.compose.test.manifest)
}
