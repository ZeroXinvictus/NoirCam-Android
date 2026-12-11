# NoirCam - Adaptive Native Android Camera System

NoirCam adalah aplikasi kamera Android native (Kotlin + Jetpack Compose + CameraX 1.4.2 + Camera2 Interop) bertema Dark Minimalist Modern dengan sistem deteksi kapabilitas hardware otomatis (Lock / Unlock Engine).

## Kompatibilitas Android

- **Minimum SDK**: Android 7.0 Nougat (API 24) - mendukung sekitar 97% lebih perangkat Android aktif dengan dukungan penuh Camera2 API dan CameraX.
- **Target & Compile SDK**: Android 15 (API 35) dengan Scoped Storage (`MediaStore`) otomatis untuk Android 10+ dan fallback izin penyimpanan untuk Android 7-9.

## Fitur Utama

1. **Hardware Lock / Unlock System (`HardwareCapabilityEngine`)**
   Setiap kali aplikasi dibuka atau lensa diganti (Belakang / Depan), mesin akan membaca `CameraCharacteristics` (Camera2) dan `Recorder.getVideoCapabilities()` (CameraX) secara real-time untuk mengunci (`LOCKED`) atau membuka (`UNLOCKED`) 14 kapabilitas:
   - Resolusi Video: HD 720p, Full HD 1080p, Ultra HD 4K (2160p)
   - High Frame Rate: 60 FPS
   - Stabilisasi: Electronic Image Stabilization (EIS), Optical Image Stabilization (OIS), dan Preview Stabilization
   - Vendor Extensions: Hardware HDR Photo dan Hardware Night Engine
   - Kontrol Sensor: Pro Manual Exposure (EV), RAW DNG Capability, LED Flash Unit, Extended Zoom Range, dan Gyroscope Horizon Leveler
   - Jika fitur tidak didukung perangkat, tombol otomatis berstatus `LOCKED` dengan ikon gembok dan menampilkan alasan teknis saat ditekan.

2. **Stabilisasi Multi-Lapis**
   - Mengaktifkan OIS (`LENS_OPTICAL_STABILIZATION_MODE_ON`), Video EIS (`setVideoStabilizationEnabled`), dan Live Preview Stabilization (`setPreviewStabilizationEnabled`) sesuai kapabilitas perangkat.
   - Dilengkapi **Horizon Stabilizer Overlay** berbasis sensor orientasi secara real-time di viewfinder.

3. **Mode Foto HD & Video**
   - Foto HD menggunakan `CAPTURE_MODE_MAXIMIZE_QUALITY` dengan opsi rasio `4:3` dan `16:9`.
   - Video mendukung perpindahan kualitas 720P / 1080P / 4K serta 30FPS / 60FPS dengan penyimpanan langsung ke `DCIM/NoirCam`.

4. **Dark Minimalist Modern UI v5 (Zero Emoji)**
   - Palet OLED Matte Black (`#050507`), aksen amber (`#FFC83D`), panel kaca translusen dengan scrim gradien, tipografi monospace teknis untuk angka dan label, serta ikon vector Material tanpa emoji.
   - Animasi spring pada tombol, zoom, mode, shutter, dan toggle, plus umpan balik haptic.
   - Carousel mode otomatis memusatkan mode aktif; tombol ganti kamera berputar; reticle fokus beranimasi.
   - Splash screen native, ikon adaptif dengan varian monochrome (Android 13+ themed icon).

5. **Pengaturan Tersimpan (DataStore)**
   Mode, resolusi, FPS, rasio, flash, timer, filter, grid, horizon, HDR, stabilisasi, dan opsi kualitas dipulihkan saat aplikasi dibuka lagi, lalu divalidasi ulang terhadap kapabilitas hardware.

## Cara Build di Android Studio

1. Ekstrak file `NoirCam-Android-Full-Project.zip`.
2. Buka folder `NoirCam` menggunakan **Android Studio Meerkat (2024.3) atau lebih baru** dengan **JDK 17**.
3. Tunggu proses **Gradle Sync** selesai (Android Studio akan mengunduh Gradle 8.11.1 dan library CameraX/Compose secara otomatis).
4. Hubungkan HP Android (USB Debugging aktif) atau jalankan Emulator, lalu klik **Run** atau pilih **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Build Otomatis (GitHub Actions)

Setiap push ke `main` membangun APK debug dan release (ditandatangani dengan debug key sehingga langsung bisa diinstal) lalu menerbitkannya ke GitHub Release bertag `latest` dan sebagai artifact `NoirCam-APK`.
