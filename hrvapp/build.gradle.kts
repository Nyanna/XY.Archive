plugins {
    id("com.android.application") version "8.5.2"
}

layout.buildDirectory.set(layout.projectDirectory.dir(".build"))

android {
    namespace = "xy.hrvapp"
    compileSdk = 34

    defaultConfig {
        applicationId = "xy.hrvapp"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
