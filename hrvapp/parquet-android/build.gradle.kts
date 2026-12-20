plugins {
    id("com.android.library")
}

layout.buildDirectory.set(rootProject.layout.buildDirectory.dir("parquet-android"))

android {
    namespace = "com.molo17.parquetkt"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        lintConfig = file("lint.xml")
    }

    sourceSets.named("main") {
        kotlin.srcDir(rootProject.file("tools/molo17-parquetkt/src/main/kotlin"))
    }
}

dependencies {
    implementation("org.xerial.snappy:snappy-java:1.1.10.12")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("com.github.luben:zstd-jni:1.6.0-2")
    implementation(kotlin("reflect"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.slf4j:slf4j-api:2.0.20")
}
