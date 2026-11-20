import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("com.google.devtools.ksp") version "2.3.10"
    id("com.google.android.libraries.mapsplatform.secrets-gradle-plugin")
}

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
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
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

    // Kiểm thử trên thiết bị
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

secrets {
    propertiesFileName = "secrets.properties"
    defaultPropertiesFileName = "local.defaults.properties"
}