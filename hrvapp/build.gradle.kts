plugins {
    id("com.android.application") version "9.5.3"
    id("com.android.library") version "9.5.3" apply false
}

layout.buildDirectory.set(layout.projectDirectory.dir(".build"))

android {
    namespace = "xy.hrvapp"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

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

dependencies {
    implementation(project(":parquet-android"))
    implementation("com.google.protobuf:protobuf-javalite:4.37.1")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    implementation("androidx.work:work-runtime:2.12.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213")
}
