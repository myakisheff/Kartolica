import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val keysProperties = Properties().apply {
    val file = rootProject.file("keys.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.kartolika.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.kartolika.app"
        minSdk = 26
        targetSdk = 37
        // versionCode автоматический: CI передаёт VERSION_CODE (номер запуска CI),
        // каждая CI-сборка монотонно выше предыдущей и ставится поверх старой.
        // В Android Studio fallback = 1. versionName меняется вручную — когда
        // релиз считаем семантически новым; тег релиза в CI строится как
        // v<versionName>.<run_number> и совпадает с версией APK.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "MAPKIT_API_KEY",
            "\"${keysProperties.getProperty("MAPKIT_API_KEY", "")}\""
        )
        buildConfigField("String", "SUPABASE_URL", "\"${keysProperties["SUPABASE_URL"]}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${keysProperties["SUPABASE_ANON_KEY"]}\"")
        // Yandex Object Storage (фото меток): пустые значения = функция выключена.
        buildConfigField("String", "YS3_BUCKET", "\"${keysProperties.getProperty("YS3_BUCKET", "")}\"")
        buildConfigField("String", "YS3_ACCESS_KEY_ID", "\"${keysProperties.getProperty("YS3_ACCESS_KEY_ID", "")}\"")
        buildConfigField("String", "YS3_SECRET_ACCESS_KEY", "\"${keysProperties.getProperty("YS3_SECRET_ACCESS_KEY", "")}\"")
    }

    buildTypes {
        release {
            // Личный проект: релиз подписан debug-ключом, чтобы APK можно было
            // устанавливать. При выходе в публикацию заменить на боевой keystore.
            signingConfig = signingConfigs.getByName("debug")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime.saveable)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room3.common)
    implementation(libs.androidx.room3.runtime)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.maps.mobile)

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    // supabase
    implementation(platform("io.github.jan-tennert.supabase:bom:3.9.0"))
    implementation(libs.postgrest.kt)

    // Ktor — движок OkHttp: нативный connect timeout (15 с), ретраи коннекта
    implementation("io.ktor:ktor-client-okhttp:3.6.3")
    ksp("androidx.room3:room3-compiler:3.0.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")

    implementation("androidx.core:core-splashscreen:1.2.0")
}