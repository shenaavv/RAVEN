# Outline Presentasi RAVEN v2 (6 slide)

Setiap slide menunjuk kode nyata agar sinkron dengan implementasi.

1. **Masalah & solusi**
   - Pencatat gerak (Strava) fokus ke metrik; peta/AI hanya membantu mencari tempat.
   - RAVEN menyatukan AI Location Concierge + rute jalan kaki + perekaman sesi.
   - Kode: `ui/map/MapFragment`, `ui/chat/ChatSheet`, `ui/jejak/JejakFragment`.

2. **Arsitektur MVVM & background thread**
   - Activity/Fragment hanya UI; state di ViewModel (`LiveData`), data lewat Repository singleton.
   - Background: `AppExecutors` (`ExecutorService`), hasil kembali ke main thread.
   - Kode: `ui/saya/SayaViewModel`, `data/SessionRepository`, `data/AppExecutors`, `ui/Event`.

3. **AI vibe → rekomendasi → rute (dengan fallback)**
   - Gemini REST memetakan kalimat ("jalan sore santai cari kafe & taman") ke `AiIntent`.
   - Tanpa key atau internet, fallback kata kunci lokal tetap bekerja (mis. "santai" → taman, mode jalan kaki).
   - Data tempat dari OSM (Overpass/Photon), rute OSRM/routed-foot.
   - Kode: `data/AiRepository`, `data/RecommendationRepository`, `data/RouteRepository`, tes `ConciergeTest`.

4. **Perekaman sesi & riwayat (Room + Foreground Service)**
   - `TrackingService` (foreground) merekam GPS, langkah, akselerometer, cahaya; disimpan ke Room tabel `sessions`.
   - Riwayat Jejak: ketuk sesi → metrik dan sketsa rute offline (`RouteSketchView`).
   - Kode: `tracking/TrackingService`, `data/db/ActivityDao`, `ui/jejak/SessionDetailSheet`.

5. **Sensor & izin (minimal 3 sensor, peran nyata)**
   - GPS/FusedLocation: jarak dan rute sesi serta peta.
   - Akselerometer + sensor langkah: hitung langkah dan deteksi jatuh (`sensors/FallDetector`).
   - Magnetometer (kompas): arah panah di AR (`sensors/HeadingProvider`, `ui/ar`).
   - Cahaya: dicatat saat sesi (`tracking/TrackingService`).
   - Tab Saya menampilkan sensor mana yang tersedia di perangkat (`ui/saya/SayaViewModel`).
   - Izin: runtime permission di Activity/Fragment (`ui/jejak/JejakFragment`).

6. **Demo, batasan jujur & rencana lanjut**
   - Demo: vibe jalan → rekomendasi → rute → mulai sesi → riwayat & detail rute.
   - Skenario offline: pesan jujur, fallback lokal berjalan.
   - Batasan: penanda titik saat sesi (Fitur B.2) belum dikerjakan; API key hanya dari `secrets.properties`.
