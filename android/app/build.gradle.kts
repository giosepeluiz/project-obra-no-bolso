import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Lê config/google.local.toml (opcional e fora do Git) para injetar Client ID Android no BuildConfig.
fun lerTomlSimples(arquivo: java.io.File, secaoAlvo: String, chaveAlvo: String): String {
    if (!arquivo.exists()) return ""
    var secao = ""
    for (bruta in arquivo.readLines()) {
        // Corta o comentário fora de aspas: a chave da API pode conter "#".
        var aspas: Char? = null
        val corte = bruta.indexOfFirst { c ->
            when {
                aspas == null && c == '#' -> true
                aspas == null && (c == '"' || c == '\'') -> { aspas = c; false }
                c == aspas -> { aspas = null; false }
                else -> false
            }
        }
        val linha = (if (corte >= 0) bruta.substring(0, corte) else bruta).trim()
        if (linha.isEmpty()) continue
        if (linha.startsWith("[") && linha.endsWith("]")) {
            secao = linha.substring(1, linha.length - 1)
            continue
        }
        if (secao != secaoAlvo) continue
        val idx = linha.indexOf('=')
        if (idx <= 0) continue
        if (linha.substring(0, idx).trim() == chaveAlvo) {
            return linha.substring(idx + 1).trim().trim('"', '\'').trim()
        }
    }
    return ""
}

fun resolverAppIdNumerico(numeroConfig: String, clientId: String): String {
    val limpo = numeroConfig.trim()
    if (limpo.isNotEmpty() && limpo.all { it in '0'..'9' }) return limpo
    val prefixo = clientId.trim().substringBefore('-').trim()
    if (prefixo.isNotEmpty() && prefixo.all { it in '0'..'9' }) return prefixo
    return ""
}

val googleLocalToml = rootProject.file("../config/google.local.toml")
val googleClientDebug = lerTomlSimples(googleLocalToml, "android", "client_id_debug").replace("\"", "\\\"")
val googleClientRelease = lerTomlSimples(googleLocalToml, "android", "client_id_release").replace("\"", "\\\"")
val googlePickerApiKey = lerTomlSimples(googleLocalToml, "picker", "api_key").replace("\"", "\\\"")
val encastresUrl = lerTomlSimples(googleLocalToml, "encastres", "url").replace("\\", "").replace("\"", "")
val encastresChave = lerTomlSimples(googleLocalToml, "encastres", "api_key").replace("\\", "\\\\").replace("\"", "\\\"")
val googleAppIdRaw = lerTomlSimples(googleLocalToml, "projeto", "numero_do_projeto").replace("\"", "\\\"")

// Fonte única da versão: lê a versão do workspace em ../Cargo.toml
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

    // Chave própria do projeto (fora do Git). A mesma assina o APK de teste e o de lançamento,
    // para o app instalado atualizar por cima sem desinstalar e o login Google (SHA-1) continuar valendo.
    val keystoreFase0 = rootProject.file("../provas/keys/debug.keystore")
    signingConfigs {
        if (keystoreFase0.exists()) {
            getByName("debug") {
                storeFile = keystoreFase0
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
            create("lancamento") {
                storeFile = keystoreFase0
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        debug {
            val cid = googleClientDebug.ifEmpty { googleClientRelease }
            val appIdDebug = resolverAppIdNumerico(googleAppIdRaw, cid)
            buildConfigField("boolean", "GOOGLE_CONFIGURADO", cid.isNotEmpty().toString())
            buildConfigField("String", "GOOGLE_ANDROID_CLIENT_ID", "\"$cid\"")
            buildConfigField("String", "GOOGLE_PICKER_API_KEY", "\"$googlePickerApiKey\"")
            buildConfigField("String", "GOOGLE_APP_ID", "\"$appIdDebug\"")
            buildConfigField("String", "ENCASTRES_URL", "\"$encastresUrl\"")
            buildConfigField("String", "ENCASTRES_KEY", "\"$encastresChave\"")
        }
        release {
            // O APK distribuído é este: não depurável (o Play Protect trata APK de depuração como suspeito).
            // Mesma chave do teste, então vale o mesmo cliente OAuth quando não há um próprio de lançamento.
            val cidRelease = googleClientRelease.ifEmpty { googleClientDebug }
            val appIdRelease = resolverAppIdNumerico(googleAppIdRaw, cidRelease)
            if (keystoreFase0.exists()) signingConfig = signingConfigs.getByName("lancamento")
            isDebuggable = false
            buildConfigField("boolean", "GOOGLE_CONFIGURADO", cidRelease.isNotEmpty().toString())
            buildConfigField("String", "GOOGLE_ANDROID_CLIENT_ID", "\"$cidRelease\"")
            buildConfigField("String", "GOOGLE_PICKER_API_KEY", "\"$googlePickerApiKey\"")
            buildConfigField("String", "GOOGLE_APP_ID", "\"$appIdRelease\"")
            buildConfigField("String", "ENCASTRES_URL", "\"$encastresUrl\"")
            buildConfigField("String", "ENCASTRES_KEY", "\"$encastresChave\"")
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
    implementation(libs.play.services.auth)

    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    implementation(libs.androidx.media3.common)

    implementation(libs.androidx.work.runtime.ktx)
    implementation("net.java.dev.jna:jna:5.15.0@aar")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.json:json:20240303")
}
