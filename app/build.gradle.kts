import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

val keystorePropertiesFile = rootProject.file("keystore.properties")
val signingPropertyNames = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")

fun parseKeystoreProperties(file: File): Map<String, String> {
    val parsed = linkedMapOf<String, String>()
    file.useLines { lines ->
        lines.forEachIndexed { index, line ->
            val lineNumber = index + 1
            val content = line.trimStart()
            if (content.isBlank() || content.startsWith("#")) return@forEachIndexed

            val delimiter = line.indexOf('=')
            require(delimiter > 0) {
                "keystore.properties line $lineNumber must use key=value"
            }
            val key = line.substring(0, delimiter)
            require(key in signingPropertyNames) {
                "keystore.properties has unknown key '$key' on line $lineNumber"
            }
            require(key !in parsed) {
                "keystore.properties has duplicate key $key on line $lineNumber"
            }
            val value = line.substring(delimiter + 1)
            require(value.isNotBlank()) {
                "keystore.properties must define a non-blank $key"
            }
            parsed[key] = value
        }
    }
    signingPropertyNames.forEach { key ->
        require(key in parsed) { "keystore.properties is missing key $key" }
    }
    return parsed
}

val keystoreProperties = if (keystorePropertiesFile.isFile) {
    parseKeystoreProperties(keystorePropertiesFile)
} else {
    emptyMap()
}

fun requiredSigningProperty(name: String): String =
    keystoreProperties[name].orEmpty().also {
        require(it.isNotBlank()) { "keystore.properties must define a non-blank $name" }
    }

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.carepill.family"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.carepill.family"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePropertiesFile.isFile) {
            create("releaseLocal") {
                val configuredStoreFile = rootProject.file(requiredSigningProperty("storeFile"))
                require(configuredStoreFile.isFile) {
                    "keystore.properties storeFile does not exist"
                }
                storeFile = configuredStoreFile
                storePassword = requiredSigningProperty("storePassword")
                keyAlias = requiredSigningProperty("keyAlias")
                keyPassword = requiredSigningProperty("keyPassword")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (keystorePropertiesFile.isFile) {
                signingConfig = signingConfigs.getByName("releaseLocal")
            }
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

    sourceSets {
        getByName("androidTest").assets.directories.add("schemas")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(platform(libs.androidx.compose.bom))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.room.testing)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
