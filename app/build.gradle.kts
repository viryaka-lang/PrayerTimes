import java.util.Properties

plugins {
    id("com.android.application")
}

// Upload key for Google Play, kept out of the build file (see keystore.properties).
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "com.ptimes.rabat"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ptimes.rabat"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("upload") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // NotificationCompat and ContextCompat.
    implementation("androidx.core:core:1.17.0")
    // Radio Mohammed VI: media session for Android Auto, the notification and the app.
    implementation("androidx.media3:media3-session:1.11.1")
}
