plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "mx.com.sierrasurenlinea.chofer"
    compileSdk = 36

    defaultConfig {
        applicationId = "mx.com.sierrasurenlinea.chofer"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.1"

        val apiUrl = providers.gradleProperty("apiUrl").get()
        buildConfigField("String", "API_URL", "\"$apiUrl\"")
    }

    // Llave fija para el APK que se descarga del sitio (la misma de la app de clientes, en los
    // secretos TWA_KEYSTORE_* del repo). Sin ella, release sale sin firmar y el CI usa debug.
    signingConfigs {
        val llave = System.getenv("CHOFER_KEYSTORE")
        if (llave != null) {
            create("fija") {
                storeFile = file(llave)
                storePassword = System.getenv("CHOFER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CHOFER_KEY_ALIAS") ?: "sierrasur"
                keyPassword = System.getenv("CHOFER_KEY_PASSWORD") ?: System.getenv("CHOFER_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            signingConfig = signingConfigs.findByName("fija")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.play.services.location)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
