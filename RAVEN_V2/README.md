# RAVEN - Real-time AI Vision & Environment Navigator
**Context-Aware Android Navigation with AI Chatbot, Camera Vision, and Live Google Maps Place Discovery**

Android (Java + XML). Peta Google Maps + penemuan tempat langsung dari OpenStreetMap (Overpass, Photon) + chatbot AI Gemini (teks & foto) + kamera AR navigasi + rekam sesi olahraga.

## Arsitektur

MVVM (Java + XML, ViewModel + LiveData). Activity/Fragment hanya mengurus UI; state di ViewModel; data lewat Repository; network di background thread (`AppExecutors`).

```
com.example.raven
├── data/                 Repository + akses jaringan
│   ├── AppExecutors      thread I/O bersama + posting ke main thread
│   ├── PlaceRepository   Overpass (kategori) + Photon (nama), cache 10 menit
│   ├── RouteRepository   OSRM / routed-car / routed-foot
│   ├── AiRepository      Gemini REST, fallback AI lokal (mode offline)
│   ├── LocationRepository lokasi terakhir (LiveData), dipakai peta & chat
│   ├── SessionRepository  riwayat sesi olahraga (Room), dipakai Jejak & TrackingService
│   ├── EmergencyContactRepository  nama + kontak darurat (SharedPreferences)
│   ├── Http, OsmCategory, OpeningHours, RepoCallback, ApiKeys
│   ├── RecommendationRepository  3 rekomendasi + alasan dari data; PlaceHistory (favorit/kunjungan)
│   ├── db/               RavenDatabase (raven.db), ActivityDao, ActivityRecord (tabel sessions)
│   └── model/            Place, PlaceQuery, AiIntent, Recommendation, EmergencyContact
├── ui/
│   ├── Event             event sekali pakai (Toast/Snackbar/kamera) agar tidak muncul ulang saat diputar
│   ├── main/             MainActivity: bottom nav Peta · Jejak · Saya (fragment show/hide), FallDetector
│   ├── map/              MapFragment (View) + MapsViewModel, kartu tempat, baris kategori,
│   │                     clustering (PlaceClusterRenderer, MarkerFactory), RouteRenderer, PlaceUi
│   ├── jejak/            JejakFragment (rekam sesi) + JejakViewModel, SessionAdapter (riwayat)
│   ├── saya/             SayaFragment (profil, kontak darurat, tentang)
│   ├── chat/             ChatSheet (BottomSheetDialogFragment) + ChatViewModel, ChatAdapter, ChatItem
│   ├── emergency/        EmergencyActivity + EmergencyViewModel, EmergencySettingsActivity
│   │                     + EmergencySettingsViewModel, EmergencyActions (intent SMS/WA/telepon)
│   └── ar/               ArNavigatorActivity + ArViewModel
├── sensors/              FallDetector, HeadingProvider (lifecycle observer); SensorHub, LocationTracker (sesi)
├── tracking/             TrackingService (foreground), TrackingManager, TrackingState, Notifications
├── util/                 NavMath (bearing/jarak murni), Fmt (format), Geo (haversine)
└── RavenApp
```

Alur data:

```
MapFragment ──aksi───▶ MapsViewModel ──▶ PlaceRepository / RouteRepository ──▶ AppExecutors.io ──▶ Http
     ▲                      │  ▲
     └──── LiveData ────────┘  │ pickFromChat(tempat, semua hasil)
                               │
ChatSheet ──aksi──▶ ChatViewModel ──▶ AiRepository / PlaceRepository
     ▲                   │
     └──── LiveData ─────┘
GPS (MapFragment) ▶ MapsViewModel.onLocation ──▶ LocationRepository ◀── dibaca ChatViewModel
```

- Kedua ViewModel di-scope ke `MainActivity`, jadi hasil pencarian, rute, dan isi chat bertahan saat layar diputar.
- ViewModel tidak menyimpan referensi Activity, View, atau `GoogleMap`. MapFragment menggambar ulang marker & rute dari state saat peta siap.
- Pesan sekali pakai (Toast, Snackbar "Coba lagi", gerak kamera) dibungkus `Event` agar tidak terulang setelah rotasi.
- Sesi olahraga: `JejakFragment` memulai `TrackingService` (foreground, tipe location). Service menulis state ke `TrackingManager` (LiveData) dan menyimpan sesi selesai ke Room lewat `SessionRepository`.
