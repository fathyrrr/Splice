# Catatan Kepatuhan & Batasan Penggunaan

**Splice** adalah proyek aplikasi utilitas Android pribadi (*personal side-loaded app*, tidak dipublikasikan ke Google Play Store).

## Ruang Lingkup Penggunaan yang Diizinkan
Penggunaan aplikasi ini diarahkan untuk:
- Materi berlisensi bebas (Creative Commons, domain publik, atau konten open-access).
- Arsip pribadi atas media yang Anda miliki hak akses atau izin penyimpanannya.
- Kebutuhan riset, dokumentasi teknis, atau pembelajaran internal sesuai ketentuan layanan masing-masing platform sumber.

## Prinsip Privasi & Penyimpanan
- **Tanpa Vault/Library Internal**: Splice tidak menyimpan koleksi media, tagging topik, atau catatan pengguna di dalam database aplikasi.
- **Ekspor Langsung (Scoped Storage / MediaStore)**: File hasil konversi MP3/MP4 langsung ditulis ke folder tujuan perangkat (`Download/Splice`, `Music/Splice`, atau `Movies/Splice`).
- **Room Database Minimalis**: Hanya menyimpan metadata antrean aktif, antrean offline, dan riwayat status proses (berhasil/gagal + kode alasan gagal) agar fitur retry, deduplication, dan pemulihan otomatis offline berfungsi.
- **Tanpa Bypass Proteksi**: Konten privat, dilindungi DRM, atau membutuhkan sesi login tidak dibypass. Kegagalan akan dicatat dengan rapi melalui `FallbackHandler` disertai opsi **Salin Link** dan **Ulangi**.
