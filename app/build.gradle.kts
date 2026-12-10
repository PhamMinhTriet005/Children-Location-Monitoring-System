import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) {
        file.inputStream().use(::load)
    }
}

fun localProp(key: String, defaultValue: String): String {
    return (localProps.getProperty(key) ?: defaultValue).replace("\"", "\\\"")
}

android {
    namespace = "com.example.clms"
    compileSdk {
        version = release(37) {
        }
    }

    defaultConfig {
        applicationId = "com.example.clms"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "DEFAULT_API_BASE_URL",
            "\"${localProp("clms.api.baseUrl", "http://10.0.2.2:8000")}\""
        )
        buildConfigField(
            "String",
            "DEFAULT_LAN_API_BASE_URL",
            "\"${localProp("clms.api.lanBaseUrl", "http://192.168.1.8:8000")}\""
        )
        buildConfigField(
            "String",
            "DEFAULT_MQTT_HOST",
            "\"${localProp("clms.mqtt.host", "localhost")}\""
        )
        buildConfigField(
            "int",
            "DEFAULT_MQTT_PORT",
            localProps.getProperty("clms.mqtt.port", "8883").toIntOrNull()?.toString() ?: "8883"
        )
        buildConfigField(
            "boolean",
            "DEFAULT_MQTT_TLS",
            localProps.getProperty("clms.mqtt.tls", "true").toBooleanStrictOrNull()?.toString()
                ?: "true"
        )
        buildConfigField(
            "String",
            "DEFAULT_MQTT_USERNAME",
            "\"${localProp("clms.mqtt.username", "")}\""
        )
        buildConfigField(
            "String",
            "DEFAULT_MQTT_PASSWORD",
            "\"${localProp("clms.mqtt.password", "")}\""
        )
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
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
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.material)
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.location)
    implementation(libs.paho.mqtt)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
