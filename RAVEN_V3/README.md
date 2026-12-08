# RAVEN

**Real-time AI Vision & Environment Navigator** — aplikasi Android (Java + XML Views, MVVM) yang menggabungkan
pelacakan aktivitas ala game lokasi (basis **ATLAS**) dengan keselamatan, navigasi AR, input suara, dan penemuan tempat (fitur unggulan **RAVEN**).

## Fitur

| Area | Isi |
|------|-----|
| **Beranda** | Level, XP, koin, streak, misi aktif, saran AI harian, jalan pintas ke Sensor & Keselamatan |
| **Peta** | Google Maps (gaya malam otomatis), posisi live, zona rebutan, rekam sesi lari/jalan/sepeda, **chip kategori tempat terdekat (OpenStreetMap)**, **Rute** (OSRM) dan **AR** ke zona/tempat terpilih |
| **Misi** | Misi harian + klaim hadiah |
| **Coach** | Chat AI Gemini dengan konteks statistik, **input suara**, dan jawaban tempat terdekat dari data OSM |
| **Riwayat** | Semua sesi tersimpan (Room) |
| **Sensor** | GPS, pedometer, akselerometer, cahaya, kompas, status deteksi jatuh, kontak darurat |
| **Keselamatan** | Tombol **SOS** di semua layar (tekan lama = simulasi), **deteksi jatuh**, layar darurat (hitung mundur, SMS/WhatsApp siap kirim, 112/119, RS terdekat) |
| **AR Navigator** | Kamera CameraX + panah arah, jarak, petunjuk belok, deteksi sampai |

> Navigasi bawah memuat 5 tab (batas `BottomNavigationView`). Layar **Sensor** dibuka dari Beranda; tombol Back kembali ke tab asal.

## Arsitektur

```
com.example.raven
├── RavenApp.java               # Application + container (DB, repository, coach, sensor); validasi API key
├── ui/main/MainActivity.java   # satu Activity, BottomNavigation 5 tab, tombol SOS global, FallDetector
├── data/
│   ├── (ATLAS)  AppDatabase, GameDao, GameRepository, ActivityRecord, CaptureZone, Mission, Profile   # Room
│   ├── (RAVEN)  ApiKeys, Http, AppExecutors, LocationRepository, PlaceRepository, RouteRepository,
│   │            OsmCategory, OpeningHours, EmergencyContactRepository, RepoCallback, model/{Place, EmergencyContact}
├── sensors/    LocationTracker, SensorHub (+fabrik FallDetector) | FallDetector, HeadingProvider, SpeechInput
├── tracking/   TrackingService (foreground, type=location, + FallDetector), TrackingManager, TrackingState, Notifications
├── ai/         GeminiClient (REST/OkHttp, key via ApiKeys), AiCoach
├── ui/         Home/Map/Missions/Coach/History/Sensors Fragment, GameViewModel, CoachViewModel, Event
│   ├── adapter/    ChatAdapter, HistoryAdapter, MissionAdapter
│   ├── ar/         ArNavigatorActivity, ArViewModel
│   └── emergency/  EmergencyActivity, EmergencySettingsActivity, EmergencyActions, + ViewModel
└── util/       Fmt, Geo, NavMath
```

Alur terhubung:
- `GameViewModel` meneruskan lokasi ke `LocationRepository` → dipakai AR, layar darurat, pencarian tempat, dan Coach.
- Saat sesi rekam berjalan, `TrackingService` menjalankan `FallDetector` (lewat `SensorHub`). Jatuh → notifikasi heads-up/full-screen + layar darurat. Saat tidak merekam, `MainActivity` yang menjaga selama aplikasi terbuka.
- Darurat memakai **intent** (dialer, SMS, WhatsApp). Izin `CALL_PHONE`/`SEND_SMS` sengaja tidak diminta.
- Data tempat dan rute memakai OSM (Overpass, Photon, OSRM) dengan User-Agent `RAVEN-Android/1.0`; kegagalan jaringan ditampilkan jujur, rute gagal ditandai garis lurus putus-putus.

## Setup

1. Buka folder ini di Android Studio (JDK 17, Gradle wrapper 8.9, AGP 8.5.2).
2. Salin `secrets.properties.example` menjadi `secrets.properties`, isi:
   - `MAPS_API_KEY` — Maps SDK for Android (hanya untuk tampilan peta)
   - `GEMINI_API_KEY` — Google AI Studio (opsional; tanpa key, Coach memakai mode offline)
   - `GEMINI_MODEL` — default `gemini-2.0-flash`
3. `local.defaults.properties` hanya berisi placeholder (ikut di-commit). Key baru wajib ditambahkan di sana juga.
4. Jalankan `./gradlew assembleDebug`.

`secrets.properties` tidak boleh di-commit (sudah di `.gitignore`). CI (`.github/workflows/build.yml`) menulisnya dari GitHub Secrets.

## Izin

Lokasi, aktivitas fisik, notifikasi, foreground service (location), kamera (AR), mikrofon (suara Coach), getar, full-screen intent (peringatan jatuh).

## Rumus game
- Level = `1 + XP / 500`
- XP sesi = `20 + 2 × (jarak/100 m)`
