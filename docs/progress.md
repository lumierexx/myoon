# Progres

## 2026-12-16 — Tahap 1: kerangka proyek

**Toolchain**
- JDK 21 (`~/develop/jdk-21`), Gradle wrapper 9.9.4 dengan checksum SHA-256 terkunci, AGP 9.5.3, dan Kotlin 2.5.0.
- SDK: ditambahkan `platforms;android-37.2` dan `build-tools;37.0.0` karena AndroidX terbaru (core 1.19, Compose BOM 2026.12) mensyaratkan compileSdk ≥ 37.1. targetSdk 36, minSdk 26.

**Build**
- `./gradlew :core:test :app:assembleDebug :app:testDebugUnitTest` → BUILD SUCCESSFUL.
- `./gradlew :app:assembleRelease` (R8, shrink, desugaring, aturan Rhino) → BUILD SUCCESSFUL, APK release unsigned sekitar 0,8 MB.

**Tes otomatis**
- `:core:test`: `TrackIdTest` lulus.

**Manual di perangkat (HP uji (Android 16), Android 16, wireless ADB)**
- APK debug terpasang, aktivitas terbuka dalam sekitar 1,4 detik, dan layar judul Myōon beserta disclaimer tampil.
