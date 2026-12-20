# HRV Collector

HRV Collector is an Android app intended to collect heart rate variability (HRV) and pulse data from wearables and forward them to a service. This initial version shows a status screen only. It does not pair with devices, collect data, or send it, and requests no permissions. Gadgetbridge is not a build or runtime dependency.

## Build and install a debug APK

The build uses JDK 17, Android SDK Platform 34, Build Tools 34.0.0, and the included Gradle wrapper. Set `JAVA_HOME` to your JDK 17 installation and `ANDROID_HOME` to your Android SDK installation.

```sh
./scripts/build.sh
adb install -r build/outputs/apk/debug/hrvapp-debug.apk
```

The app supports Android 8.0 (API 26) and later. The debug APK is signed automatically and uses the separate application ID `xy.hrvapp.debug`.

## Distribute a release APK

Distribution is by APK only. Build the unsigned release APK, then align it, sign it with your release keystore, and verify it:

```sh
./scripts/build.sh release
build_tools="$ANDROID_HOME/build-tools/34.0.0"
"$build_tools/zipalign" -f -p 4 build/outputs/apk/release/hrvapp-release-unsigned.apk hrv-collector-aligned.apk
"$build_tools/apksigner" sign --ks /path/to/release.jks --out hrv-collector.apk hrv-collector-aligned.apk
"$build_tools/apksigner" verify --verbose hrv-collector.apk
```

Distribute only the signed `hrv-collector.apk`. Users can open it on their device and allow installation from the source if Android prompts. Alternatively, install it with `adb install -r hrv-collector.apk`.