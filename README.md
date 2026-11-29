# SnipExam QR Generator

Aplikasi Android pendamping guru (**Teacher QR Management • Simple • Fast • Secure**) untuk membuat QR Code ujian SnipExam, menyimpan dan menggunakan kembali logo sekolah secara lokal, memindai QR, serta melihat kode keluar ujian.

## Fitur Utama
- **Buat QR Ujian**: Validasi link ujian HTTPS (Google Forms / Microsoft Forms), kode keluar numerik minimal 4 digit (mempertahankan angka nol di awal) dengan tombol tampil/sembunyikan, format payload wajib `LINK_UJIAN|EG|KODE_KELUAR`.
- **Verifikasi Decoder Otomatis**: QR hasil render (dengan atau tanpa logo) diverifikasi otomatis sebelum disimpan/dibagikan.
- **Kelola Logo Lokal**: Pilih JPG/JPEG/PNG/WebP lewat Android Photo Picker (tanpa izin penyimpanan luas), pratinjau sebelum simpan, ganti, dan hapus dengan konfirmasi.
- **Ekspor & Bagikan PNG**: Simpan PNG resolusi 2048 / 3000 / 4096 px ke `Pictures/SnipExam QR` melalui MediaStore atau bagikan gambar PNG melalui Android Sharesheet.
- **Scan QR & Lihat Kode Keluar**: Pemindai kamera CameraX + ML Kit yang hanya menampilkan **Kode Keluar Ujian** tanpa menampilkan URL ujian dan tanpa menyimpannya ke riwayat.
- **Riwayat Lokal**: Menyimpan metadata non-sensitif (waktu, nama file, platform, status penyimpanan, URI gambar).

## Build di GitHub Actions
Repositori ini sudah dilengkapi workflow `.github/workflows/android-build.yml`:
1. Push kode ke branch `main` atau `master` (atau jalankan manual melalui tab **Actions → Android CI Build → Run workflow**).
2. Workflow akan otomatis mendekode `debug.keystore.base64`, menjalankan unit test, dan mengompilasi `app-debug.apk`.
3. Unduh file APK siap pasang dari bagian **Artifacts → `SnipExam-QR-Generator-debug-apk`**.

### Build Release APK (Opsional)
Untuk menghasilkan `app-release.apk` di GitHub Actions, tambahkan **Repository Secrets** berikut:
- `KEYSTORE_BASE64`: Isi keystore `.jks` (alias `upload`) yang di-encode Base64.
- `STORE_PASSWORD`: Password keystore.
- `KEY_PASSWORD`: Password key alias `upload`.

## Build Lokal
```bash
base64 -d debug.keystore.base64 > debug.keystore
./gradlew :app:assembleDebug
```
