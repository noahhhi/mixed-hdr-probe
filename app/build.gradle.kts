plugins {
    id("com.android.application")
}

android {
    namespace = "org.lineageos.mixedhdrprobe"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.lineageos.mixedhdrprobe"
        minSdk = 34
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
        testInstrumentationRunner =
            "org.lineageos.mixedhdrprobe.OpticalSensorInstrumentation"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += setOf("META-INF/*")
    }
}
