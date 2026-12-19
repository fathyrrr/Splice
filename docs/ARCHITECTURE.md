# Arsitektur Modular Splice

```
app/src/main/java/com/splice/app/
├── SpliceApplication.kt        # Entry point, NotificationChannel & AppContainer init
├── MainActivity.kt             # Edge-to-edge host + ACTION_SEND / EXTRA_TEXT capture
├── di/
│   └── AppContainer.kt         # Manual DI graph (DB, Prefs, Connectivity, Engine, Scheduler)
├── network/
│   └── ConnectivityObserver.kt # StateFlow<NetworkStatus> berbasis NetworkCallback
├── data/
│   ├── db/                     # Room Database (QueueItemEntity, HistoryItemEntity, DAOs)
│   ├── prefs/                  # DataStore Preferences (folder output, aturan sumber, storage guard)
│   ├── storage/                # MediaStoreExporter & StorageGuard
│   └── repository/             # QueueRepository (single source of truth + deduplication)
├── engine/
│   ├── router/                 # UrlRouter, SourcePlatform detector, RedirectResolver
│   ├── adapter/                # SourceAdapter interface, registry, YT/TT/IG/FB/Generic adapters
│   ├── processor/              # MediaProcessor interface, Media3TransformerProcessor, FfmpegBridge
│   └── fallback/               # FallbackHandler (mapping error terstruktur, anti-crash)
├── worker/
│   ├── MediaJobWorker.kt       # CoroutineWorker + Foreground Service notification
│   ├── QueueScheduler.kt       # Penjadwalan WorkManager & pemulihan antrean offline otomatis
│   └── NotificationHelper.kt   # Progres, status selesai/gagal, dan aksi cancel
└── ui/
    ├── theme/                  # Token warna, tipografi, glassPanel, ambientObsidianBackground
    ├── components/             # GlassTopBar, SegmentedPillSelector, StatusBadgePill, dll.
    ├── navigation/             # SpliceRoutes & SpliceNavHost
    ├── home/                   # Antrean Aktif, Antrean Offline, Riwayat Status, Filter MP3/MP4
    ├── share/                  # Share Sheet Quick Capture (format, kualitas, quick trim, offline toggle)
    ├── slicer/                 # Clip & Chapter Slicer + WaveformTrimBar
    ├── player/                 # Preview Player ringan berbasis Media3 ExoPlayer
    └── settings/               # Folder Output, Storage Guard, Aturan Sumber, Diagnostik Engine, Error Log
```
