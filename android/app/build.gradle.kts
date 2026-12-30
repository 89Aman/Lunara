import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.gms.google-services")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun configValue(key: String, defaultValue: String): String {
    val fromGradle = providers.gradleProperty(key).orNull?.trim()?.takeIf { it.isNotEmpty() }
    val fromEnv = System.getenv(key)?.trim()?.takeIf { it.isNotEmpty() }
    val fromLocal = localProps.getProperty(key)?.trim()?.takeIf { it.isNotEmpty() }
    return fromGradle ?: fromEnv ?: fromLocal ?: defaultValue
}

fun escapeBuildConfig(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

val apiBaseUrl = configValue("LUNARA_API_BASE_URL", "https://lunara-jyojckuuea-ew.a.run.app")
val supabaseUrl = configValue("LUNARA_SUPABASE_URL", "http://10.0.2.2:8081")
val supabaseAnonKey = configValue("LUNARA_SUPABASE_ANON_KEY", "local-dev-anon-key")
val firebaseWebClientId = configValue("LUNARA_FIREBASE_WEB_CLIENT_ID", "")
val appLinkHost = configValue("LUNARA_APP_LINK_HOST", "lunara-jyojckuuea-ew.a.run.app")
val sentryDsn = configValue("LUNARA_SENTRY_DSN", "")
val updateRepo = configValue("LUNARA_UPDATE_REPO", "89Aman/Lunara")

val ciVersionCode = configValue("LUNARA_VERSION_CODE", "10").toIntOrNull() ?: 10
val ciVersionName = configValue("LUNARA_VERSION_NAME", "2.1.2")

val releaseKeystorePath = configValue("LUNARA_KEYSTORE_PATH", "")
val releaseKeystorePassword = configValue("LUNARA_KEYSTORE_PASSWORD", "")
val releaseKeyAlias = configValue("LUNARA_KEY_ALIAS", "")
val releaseKeyPassword = configValue("LUNARA_KEY_PASSWORD", "")
val hasReleaseSigning = releaseKeystorePath.isNotEmpty() &&
    releaseKeystorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty() &&
    file(releaseKeystorePath).exists()

android {
    namespace = "com.lunara.tracker"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.lunara.tracker"
        minSdk = 26
        targetSdk = 37
        versionCode = ciVersionCode
        versionName = ciVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "API_BASE_URL", "\"${escapeBuildConfig(apiBaseUrl)}\"")
        buildConfigField("String", "SUPABASE_URL", "\"${escapeBuildConfig(supabaseUrl)}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${escapeBuildConfig(supabaseAnonKey)}\"")
        buildConfigField("String", "FIREBASE_WEB_CLIENT_ID", "\"${escapeBuildConfig(firebaseWebClientId)}\"")
        buildConfigField("String", "APP_LINK_HOST", "\"${escapeBuildConfig(appLinkHost)}\"")
        buildConfigField("String", "SENTRY_DSN", "\"${escapeBuildConfig(sentryDsn)}\"")
        buildConfigField("String", "UPDATE_REPO", "\"${escapeBuildConfig(updateRepo)}\"")

        manifestPlaceholders["appLinkHost"] = appLinkHost

        androidResources {
            localeFilters += listOf("en", "hi", "es")
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.sentry:sentry-android:7.22.0")

    implementation(platform("com.google.firebase:firebase-bom:33.12.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
