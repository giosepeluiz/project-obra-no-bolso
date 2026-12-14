import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Fonte única da versão: lê a versão do workspace em ../Cargo.toml (PADROES §1.5)
val versaoRaiz: String = run {
    val cargoToml = rootProject.file("../Cargo.toml").readText()
    val match = Regex("""(?m)^version\s*=\s*"([^"]+)"""").find(cargoToml)
    match?.groupValues?.get(1) ?: "0.1.0"
}

val partesVersao = versaoRaiz.split(".")
val codigoVersao = (partesVersao.getOrNull(0)?.toIntOrNull() ?: 0) * 10000 +
    (partesVersao.getOrNull(1)?.toIntOrNull() ?: 0) * 100 +
    (partesVersao.getOrNull(2)?.toIntOrNull() ?: 0)

android {
    namespace = "de.arqueirover.obranobolso"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.arqueirover.obranobolso"
        minSdk = 26
        targetSdk = 35
        versionCode = codigoVersao.coerceAtLeast(100)
        versionName = versaoRaiz
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    val keystoreFase0 = rootProject.file("../provas/keys/debug.keystore")
    signingConfigs {
        if (keystoreFase0.exists()) {
            getByName("debug") {
                storeFile = keystoreFase0
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.video)
    // OCR no próprio aparelho (modelo latino incluído no APK)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.document.scanner)

    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    implementation(libs.androidx.media3.common)

    implementation(libs.androidx.work.runtime.ktx)
    implementation("net.java.dev.jna:jna:5.15.0@aar")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
