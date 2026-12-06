import java.util.Properties
import groovy.json.JsonOutput

plugins {
    id("com.google.gms.google-services") apply false
    alias(libs.plugins.android.application)
    id("com.google.devtools.ksp") version "2.3.10"
    id("com.google.android.libraries.mapsplatform.secrets-gradle-plugin")
}

val firebaseConfigured = file("google-services.json").isFile
val aiModel = providers.gradleProperty("nksAiModel").orElse("gemini-3.5-flash-lite")
val aiPreview = providers.gradleProperty("nksAiPreview").map { it.toBooleanStrict() }.orElse(false)
if (firebaseConfigured) {
    apply(plugin = "com.google.gms.google-services")
}

val debugApiUrl = providers.gradleProperty("nksDebugApiUrl").orElse("http://10.0.2.2:5080")
val releaseApiUrl = providers.gradleProperty("nksReleaseApiUrl").orElse("https://api.example.invalid")

val mapsProperties = Properties().apply {
    val defaultsFile = rootProject.file("local.defaults.properties")
    if (defaultsFile.isFile) {
        defaultsFile.inputStream().use { load(it) }
    }

    val secretsFile = rootProject.file("secrets.properties")
    if (secretsFile.isFile) {
        secretsFile.inputStream().use { load(it) }
    }
}


val mapsApiKey = mapsProperties
    .getProperty("MAPS_API_KEY", "DEFAULT_API_KEY")
    .trim()

android {
    namespace = "com.example.nhom03_nhatkyso"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.nhom03_nhatkyso"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"

        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
        buildConfigField("String", "NKS_BASE_URL", JsonOutput.toJson(releaseApiUrl.get()))
        buildConfigField("String", "NKS_AI_MODEL", JsonOutput.toJson(aiModel.get().trim()))
        buildConfigField("boolean", "NKS_AI_PREVIEW", "false")
        val googleWebClientId = providers.gradleProperty("nksGoogleWebClientId").orElse("")
        buildConfigField(
            "String",
            "NKS_GOOGLE_WEB_CLIENT_ID",
            JsonOutput.toJson(googleWebClientId.get().trim())
        )
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
        getByName("debug") {
            buildConfigField("String", "NKS_BASE_URL", JsonOutput.toJson(debugApiUrl.get()))
            buildConfigField("boolean", "NKS_AI_PREVIEW", aiPreview.get().toString())
        }
        release {
            optimization {
                enable = false
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:35.1.0"))
    implementation("com.google.firebase:firebase-ai")
    implementation("com.google.firebase:firebase-appcheck")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
    releaseImplementation("com.google.firebase:firebase-appcheck-playintegrity")

    // Room
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // Fragment và điều hướng
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.navigation:navigation-fragment-ktx:2.9.5")
    implementation("androidx.navigation:navigation-ui-ktx:2.9.5")

    // ViewModel và LiveData
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.9.4")

    // Danh sách
    implementation("androidx.recyclerview:recyclerview:1.4.0")

    // Xác thực sinh trắc học
    implementation("androidx.biometric:biometric:1.1.0")

    // Vị trí và Google Maps
    implementation("com.google.android.gms:play-services-location:21.4.0")
    implementation("com.google.android.gms:play-services-maps:20.0.0")

    // Thành phần giao diện Android
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)

    // Kiểm thử JVM
    testImplementation("org.json:json:20240303")
    testImplementation(libs.junit)

    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")

    // Kiểm thử trên thiết bị
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    //Đăng nhập bằng google
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

secrets {
    propertiesFileName = "secrets.properties"
    defaultPropertiesFileName = "local.defaults.properties"
}
