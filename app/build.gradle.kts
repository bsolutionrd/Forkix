plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.forkix.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.forkix.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "1.1.0"

        ksp {
            arg("room.schemaLocation", "$projectDir/schemas")
            arg("room.incremental", "true")
        }

        // Catalog repository URL and display name.
        val dataBaseUrl = providers.gradleProperty("forkix.data.baseUrl")
            .orElse(providers.environmentVariable("FORKIX_DATA_BASE_URL"))
            .orElse("")
            .get()
            .trim()
        val dataBackupBaseUrl = providers.gradleProperty("forkix.data.backupBaseUrl")
            .orElse(providers.environmentVariable("FORKIX_DATA_BACKUP_BASE_URL"))
            .orElse("")
            .get()
            .trim()
        val dataLegacyBaseUrl = providers.gradleProperty("forkix.data.legacyBaseUrl")
            .orElse(providers.environmentVariable("FORKIX_DATA_LEGACY_BASE_URL"))
            .orElse("")
            .get()
            .trim()
        val catalogName = providers.gradleProperty("forkix.catalog.name")
            .orElse("Catálogo FORKIX")
            .get()
        val allowUpstream = providers.gradleProperty("forkix.data.allowUpstreamFallback")
            .orElse(providers.environmentVariable("FORKIX_DATA_ALLOW_UPSTREAM_FALLBACK"))
            .orElse("false")
            .get()
        val feedbackEndpoint = providers.gradleProperty("forkix.feedback.url")
            .orElse(providers.environmentVariable("FORKIX_FEEDBACK_URL"))
            .orElse("")
            .get()
            .trim()
        val feedbackKey = providers.gradleProperty("forkix.feedback.key")
            .orElse(providers.environmentVariable("FORKIX_FEEDBACK_KEY"))
            .orElse("")
            .get()
            .trim()

        fun escaped(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")

        buildConfigField("String", "FORKIX_DATA_BASE_URL", "\"${escaped(dataBaseUrl)}\"")
        buildConfigField("String", "FORKIX_DATA_BACKUP_BASE_URL", "\"${escaped(dataBackupBaseUrl)}\"")
        buildConfigField("String", "FORKIX_DATA_LEGACY_BASE_URL", "\"${escaped(dataLegacyBaseUrl)}\"")
        buildConfigField("String", "FORKIX_CATALOG_NAME", "\"${escaped(catalogName)}\"")
        buildConfigField("boolean", "FORKIX_ALLOW_UPSTREAM_FALLBACK", allowUpstream)
        buildConfigField("String", "FORKIX_FEEDBACK_URL", "\"${escaped(feedbackEndpoint)}\"")
        buildConfigField("String", "FORKIX_FEEDBACK_KEY", "\"${escaped(feedbackKey)}\"")
    }

    val officialKeystorePath = System.getenv("FORKIX_KEYSTORE_PATH").orEmpty().trim()
    val officialKeystorePassword = System.getenv("FORKIX_KEYSTORE_PASSWORD").orEmpty()
    val officialKeyAlias = System.getenv("FORKIX_KEY_ALIAS").orEmpty().trim()
    val officialKeyPassword = System.getenv("FORKIX_KEY_PASSWORD").orEmpty()
    val officialKeystoreFile = officialKeystorePath.takeIf { it.isNotEmpty() }?.let { file(it) }
    val hasOfficialSigning = officialKeystoreFile?.isFile == true &&
        officialKeystorePassword.isNotEmpty() &&
        officialKeyAlias.isNotEmpty() &&
        officialKeyPassword.isNotEmpty()

    signingConfigs {
        create("release") {
            if (hasOfficialSigning) {
                storeFile = officialKeystoreFile
                storePassword = officialKeystorePassword
                keyAlias = officialKeyAlias
                keyPassword = officialKeyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (hasOfficialSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,INDEX.LIST,DEPENDENCIES}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.zxing.core)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    implementation(libs.kyant.backdrop)
    implementation(libs.chrisbanes.haze)
    implementation(libs.chrisbanes.haze.blur)

    testImplementation("junit:junit:4.13.2")
}
