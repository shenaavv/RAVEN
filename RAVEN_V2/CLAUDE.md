# CLAUDE.md

Panduan untuk Claude Code saat bekerja di repositori ini.

## Produk

**RAVEN, "teman jalanmu".** Dua mode dalam satu peta:

- **BANTUAN:** pengguna bercerita atau mengirim foto → AI menentukan jenis tempat dan filter → rekomendasi tempat terdekat beserta alasannya → rute → AR → SOS.
- **JEJAK:** tempat yang dikunjungi tercatat otomatis. Pengguna bisa memberi bintang, menambah foto momen, dan melengkapi koleksi tempat. Peta menampilkan bubble foto profil, bubble foto momen, dan stiker emoji kategori.

AI berperan sebagai **concierge lokasi**, **bukan** pemberi diagnosis medis atau teknis.

## Stack

- **Bahasa & UI:** Java + XML Views. **Bukan** Kotlin/Compose. `minSdk 24`, `compileSdk 34`.
- **Arsitektur:** MVVM.
  - Activity/Fragment hanya mengurus UI.
  - State disimpan di ViewModel (LiveData).
  - Data diakses lewat Repository.
  - Network dan database berjalan di background thread (`ExecutorService`).
- **Peta:** Google Maps SDK for Android, **hanya untuk tampilan** (`MAPS_API_KEY`).
- **Data tempat:** OpenStreetMap, yaitu Overpass API (kategori terdekat) dan Photon (cari nama).
- **Rute:** OSRM (kendaraan), routed-foot / OpenRouteService (jalan kaki).
- **AI:** Gemini REST (`GEMINI_API_KEY` dari Google AI Studio), tanpa SDK.
- **Penyimpanan:** Room (lokal). Tidak ada backend.

## Kondisi Kode Saat Ini (sebelum migrasi)

Bagian di atas adalah arsitektur **target**. Kondisi kode sekarang masih berbeda:

- ✅ (P2) MVVM untuk peta, chat, dan sensor:
  - `ui/map`: `MapFragment` (View) + `MapsViewModel`. `ui/chat`: `ChatSheet` (`BottomSheetDialogFragment`) + `ChatViewModel`. Keduanya di-scope ke `MainActivity` dan berkomunikasi lewat ViewModel.
  - Repository berupa singleton (`get()`) dengan method async (callback di main thread) di atas `AppExecutors`. `LocationRepository` menyimpan lokasi terakhir.
  - Event sekali pakai memakai `ui/Event`.
  - `sensors/FallDetector` dan `sensors/HeadingProvider` adalah lifecycle observer.
  - `ui/emergency`: `EmergencyActivity` + `EmergencyViewModel` (hitung mundur, fase bantuan, RS terdekat), `EmergencySettingsActivity` + `EmergencySettingsViewModel`. Kontak darurat lewat `data/EmergencyContactRepository`.
  - `ui/ar`: `ArNavigatorActivity` + `ArViewModel` (arah, jarak, deteksi sampai). Hitungan murni di `util/NavMath`.
  - Semua layar sudah MVVM. Kamera, izin, GPS (FusedLocation), getar, dan intent tetap di Activity.
- ✅ (P1) Data tempat dan rute sudah OSM:
  - `data/PlaceRepository`: Overpass + mirror, cache 10 menit, dan Photon.
  - `data/RouteRepository`: OSRM / routed-car / routed-foot.
  - `data/OsmCategory`: pemetaan kategori ↔ tag.
  - `data/OpeningHours`: parser jam buka.
  - Tidak ada lagi panggilan REST Google.
- ✅ (P3) AI = concierge lokasi (tanpa diagnosis/langkah pertolongan):
  - `AiRepository` mengembalikan `AiIntent` (intent, kategori/`name_query`, filter buka/jarak/mode, reply, emergency). Fallback lokal: kata spesifik dulu, baru kata umum, lalu vibe jalan (santai/sore/healing/piknik → taman, mode jalan kaki). Jika lebih dari satu kategori disebut, reply menyebut kebutuhan kedua.
  - `RecommendationRepository` memilih 3 tempat + alasan dari data (paling dekat, buka sekarang, favorit, pernah dikunjungi). Riwayat lewat interface `PlaceHistory` (masih `NONE`, diisi Room di P5/P6).
  - Chat menampilkan kartu rekomendasi (Rute per tempat + "Lihat semua di peta") dan baris darurat 119.
  - Unit test: `app/src/test/.../ConciergeTest` (`./gradlew testDebugUnitTest`).
- ✅ (P4) Redesain UI:
  - Tema Material3 DayNight, warna semantik (`values` + `values-night`; merah khusus SOS), dimens grid 8dp, `TextAppearance.Raven.*`.
  - `ui/main/MainActivity`: bottom nav Peta · Jejak · Saya (fragment show/hide), FallDetector.
  - `ui/map/MapFragment`: search bar = tanya AI (teks/suara/foto → ChatSheet), chip filter (Semua/Favorit/Dikunjungi/Buka sekarang), baris kategori (jumlah hanya dari cache), kartu tempat `BottomSheetBehavior` (Rute, AR, hasil lain), clustering android-maps-utils, peta gaya malam.
  - `ui/jejak`: rekam sesi lari/jalan/sepeda dengan panel gelap (jarak, waktu, pace, langkah). Sesi direkam `tracking/TrackingService` (foreground, GPS + langkah + akselerometer + cahaya) dan disimpan lewat `data/SessionRepository` ke Room (`data/db`, tabel `sessions`).
- ✅ (V2-T2) Riwayat Jejak: ketuk sesi → `ui/jejak/SessionDetailSheet` (metrik + sketsa rute lewat `RouteSketchView`, digambar sendiri sehingga offline). Rute kosong/rusak → pesan jujur, bukan data palsu.
- ✅ (V2-T3) `ui/saya`: `SayaViewModel` menampilkan status AI (key Gemini ada/tidak) dan ketersediaan sensor, serta aksi hapus riwayat sesi dengan konfirmasi.
- Belum dikerjakan: penanda titik/momen saat sesi berjalan (Fitur B.2 brief V2).
- Room hanya untuk riwayat sesi. Zona, misi, dan AI coach dari ATLAS belum dipindah.
- Font utama Atkinson Hyperlegible (`res/font`, lisensi di `licenses/`).

Perbarui bagian ini setiap kali satu tahap migrasi selesai.

## Aturan

### API key & secrets
- API key **hanya** berasal dari `secrets.properties` lewat `secrets-gradle-plugin` (`BuildConfig`). Jangan hardcode key, dan jangan commit `secrets.properties`.
- `local.defaults.properties` ikut di-commit, jadi isinya hanya boleh placeholder `DEFAULT_API_KEY`. Setiap key baru wajib ditambahkan ke file ini, karena secrets-plugin hanya membuat field `BuildConfig` untuk key yang ada di sana. Nilai kosong membuat build gagal.
- Ambil key lewat `ApiKeys` (validasi + log jelas), jangan baca `BuildConfig.*_API_KEY` langsung.

### Jaringan & data
- Setiap request ke layanan OSM **wajib** mengirim User-Agent `RAVEN-Android/1.0 (student project)` dan menghormati rate limit.
- Setiap fitur yang bergantung pada jaringan wajib punya keadaan gagal yang **jujur** (pesan jelas), bukan data palsu yang terlihat asli.
- **Jangan mengarang** koordinat atau data tempat nyata. Kalau butuh data tempat, ambil dari Overpass atau tandai TODO untuk diverifikasi manual.
- Fallback lokal AI berbasis kata kunci harus tetap berfungsi tanpa API key dan tanpa koneksi.

### Kode & proses
- Semua logika baru masuk ke ViewModel/Repository, **bukan** ke Activity.
- Tunjukkan rencana berisi daftar file yang akan diubah **sebelum** mengedit, lalu kerjakan bertahap.
- Setelah selesai, jalankan `./gradlew assembleDebug` sampai sukses.
