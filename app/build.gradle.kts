plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.velocoach.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.velocoach.app"
        minSdk = 26
        targetSdk = 34
        // En CI : -PversionCodeOverride=<run_number> -PversionNameOverride=1.0.<run_number>
        versionCode = project.findProperty("versionCodeOverride")?.toString()?.toIntOrNull() ?: 1
        versionName = project.findProperty("versionNameOverride")?.toString() ?: "0.1.0"
    }

    // Signature stable pour les mises à jour intégrées : si le keystore CI est
    // présent (généré et mis en cache par GitHub Actions), on signe aussi les
    // builds debug avec, pour que les mises à jour s'installent sans désinstallation.
    val ciKeystore = rootProject.file("keystore/velocoach.jks")
    if (ciKeystore.exists()) {
        signingConfigs {
            create("ci") {
                storeFile = ciKeystore
                storePassword = "velocoach123"
                keyAlias = "velocoach"
                keyPassword = "velocoach123"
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
        debug {
            if (ciKeystore.exists()) {
                signingConfig = signingConfigs.getByName("ci")
            }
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
}

dependencies {
    val roomVersion = "2.6.1"

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    implementation(platform("androidx.compose:compose-bom:2024.02.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
}
