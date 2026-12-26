import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.designviewer.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.designviewer.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Limit resource configurations to avoid Windows MAX_PATH issues with long locale paths
        // Vellum only supports Dutch and English (default)
        resourceConfigurations.add("en")
        resourceConfigurations.add("nl")
    }

    signingConfigs {
        val storePath = keystoreProps.getProperty("storeFile")
            ?: System.getenv("VELLUM_KEYSTORE_PATH")
            ?: "keystore/vellum-release.jks"
        val resolvedStoreFile = rootProject.file(storePath)
        val resolvedStorePassword = (keystoreProps.getProperty("storePassword")
            ?: System.getenv("VELLUM_STORE_PASSWORD")).orEmpty()
        val resolvedKeyAlias = (keystoreProps.getProperty("keyAlias")
            ?: System.getenv("VELLUM_KEY_ALIAS")).orEmpty()
        val resolvedKeyPassword = (keystoreProps.getProperty("keyPassword")
            ?: System.getenv("VELLUM_KEY_PASSWORD")).orEmpty()
        if (resolvedStoreFile.exists() &&
            resolvedStorePassword.isNotBlank() &&
            resolvedKeyAlias.isNotBlank() &&
            resolvedKeyPassword.isNotBlank()
        ) {
            create("release") {
                storeFile = resolvedStoreFile
                storePassword = resolvedStorePassword
                keyAlias = resolvedKeyAlias
                keyPassword = resolvedKeyPassword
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
            signingConfigs.findByName("release")?.let {
                signingConfig = it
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
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation(platform("androidx.compose:compose-bom:2024.11.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.11.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
