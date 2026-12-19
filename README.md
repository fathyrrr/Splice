# Splice

Aplikasi utilitas pemrosesan media pribadi untuk Android (**Kotlin + Jetpack Compose**) yang menerima tautan dari Share Sheet/Intent, mengelola antrean unduh/pemrosesan (termasuk **Offline Queue**), mengonversi atau memotong media ke **MP3/MP4**, lalu langsung mengekspor file hasilnya ke penyimpanan perangkat melalui **Scoped Storage / MediaStore** — tanpa vault/library internal, tanpa tagging topik, dan tanpa catatan.

> **Catatan Kepatuhan & Penggunaan**
> Aplikasi ini ditujukan khusus untuk penggunaan pribadi (non-Play Store) terhadap materi berlisensi bebas (mis. Creative Commons / domain publik), arsip pribadi yang Anda miliki haknya, atau kebutuhan riset/pembelajaran internal sesuai ketentuan masing-masing platform sumber. Pengguna bertanggung jawab penuh untuk mematuhi hak cipta dan ketentuan layanan sumber media.

## Arsitektur Modular

- `ui/` — Jetpack Compose UI dengan token desain **Obsidian Glass** dari Stitch (`theme`, `components`, `navigation`, `home`, `share`, `slicer`, `player`, `settings`).
- `data/db/` — Room Database **hanya** untuk antrean aktif, antrean offline, dan riwayat status proses (berhasil/gagal + error log).
- `data/prefs/` — DataStore Preferences (folder tujuan, aturan default per sumber, batas kualitas otomatis saat storage rendah, mode antrean offline/Wi-Fi).
- `data/storage/` — `MediaStoreExporter` (ekspor langsung via Scoped Storage / MediaStore) & `StorageGuard`.
- `network/` — `ConnectivityObserver` real-time berbasis `ConnectivityManager.NetworkCallback`.
- `engine/router/` — `UrlRouter` & resolver short-link redirect.
- `engine/adapter/` — `SourceAdapter` registry (YouTube, TikTok, Instagram Reels, Facebook, Generic HTTP) yang dapat diperbarui tanpa menyentuh UI.
- `engine/processor/` — Abstraksi `MediaProcessor` (Media3 Transformer untuk pemrosesan on-device & hook `FfmpegBridgeAdapter` siap ABI Android).
- `engine/fallback/` — `FallbackHandler` untuk kegagalan ekstraksi (private, login-wall, rate-limit, endpoint berubah, offline, storage penuh) tanpa crash.
- `worker/` — `WorkManager` + Foreground Service notification untuk progres, pembatalan, retry, dan pemulihan otomatis saat koneksi kembali.

## Tahap Implementasi (Milestone)

1. **Fondasi project** — Struktur modular, token desain Stitch, navigasi, preferensi, dan deteksi konektivitas.
2. **Share Intent & Queue MVP** — Tangkap `ACTION_SEND` / `EXTRA_TEXT`, simpan ke Room, tampilkan di Home Queue & Recent History, jalankan WorkManager pipeline.
3. **Extraction & Processor integration** — Source Adapter + Media Processor + ekspor langsung MediaStore + Fallback Handler.
4. **Slicer & Preview Player** — Clip & Chapter Slicer, deduplication antrean, Storage Guard, dan preview Media3 ExoPlayer.
5. **Hardening** — Uji edge-case, unit test, dokumentasi signing APK lokal yang konsisten, dan verifikasi build.

## Signing APK Lokal Konsisten (Agar Update Tidak Menghapus Riwayat)

1. Salin `keystore.properties.example` menjadi `keystore.properties` (sudah masuk `.gitignore`).
2. Buat keystore pribadi sekali saja:
   ```bash
   keytool -genkeypair -v -keystore splice-release.jks -alias splice -keyalg RSA -keysize 2048 -validity 10000
   ```
3. Jalankan `./gradlew assembleRelease` di Android Studio atau terminal.
