# Riset Fitur Bernilai Tinggi untuk Pengembangan AA-Bridge (Pasca v1.8.0)

Dokumen ini merangkum hasil investigasi terhadap sumber primer di repositori **AA-Bridge** (`main` v1.8.0, commit `31f1349`), branch fork komunitas yang sudah di-fetch, repositori referensi **aabridge-xl7** v1.17.1, serta dokumentasi resmi Android/AOSP.

Tujuannya adalah memetakan fitur-fitur penting dan berdampak tinggi yang **belum ada** di `main` v1.8.0, mengevaluasi tingkat kesulitan integrasinya, serta menghindari duplikasi terhadap fitur yang sudah masuk di v1.8.0.

---

## 1. Status Baseline AA-Bridge v1.8.0 (`main`)

Sebelum merekomendasikan fitur baru, berikut fitur komunitas yang **sudah terintegrasi** di `main` (`31f1349`) sehingga tidak perlu dikerjakan ulang:

- **Driving Status & Pembukaan Keyboard Maps**: `DrivingMonitor.kt` (`DrivingState` berbasis kecepatan GPS) dan `AaSessionProbe.kt` (baris 73–77, 577) sudah mengirim `DRIVING_STATUS_UNRESTRICTED` / `DRIVING_STATUS_MOVING` untuk sensor `SENSOR_DRIVING_STATUS = 13`.
- **Multi-touch di sisi Android Auto**: `AaCarPresentation.kt` (baris 85–135), `AaPreviewActivity.kt` (baris 71–94), dan `AaSessionProbe.kt` (baris 260–285) sudah mendukung multi-pointer ke Android Auto. *(Catatan: sisi penerimaan sentuhan dari CarbitLink di `MirrorChannels.kt` masih single-touch — lihat rekomendasi P0.3).*
- **In-Car Fullscreen WebView & Keyboard Virtual**: `CarBrowserOverlay.kt` (baris 36–454) sudah menyediakan overlay browser fullscreen (termasuk shortcut YouTube) dengan keyboard QWERTY bawaan di display mobil.
- **Profil Mobil (`CarProfiles`)**: `CarProfiles.kt` (baris 14–70) sudah menyimpan dan memuat preset pengaturan per mobil (resolusi, orientasi, FPS, bitrate, DPI, fill mode, audio route).
- **Tombol Setir XL7 / EasyConnection**: `CarKeyDispatcher.kt` (baris 19–65) sudah memetakan kode tombol `1045–1050` dan keycode media standar ke `AaSessionProbe.sendKeyEvent()` dengan fallback `AudioManager.dispatchMediaKeyEvent()`.
- **Fitur Pendukung Lainnya**: `ParkingLocator.kt` / `ParkingFix.kt`, `HotspotDiscovery.kt`, `ConnectWidget.kt`, `NightMode.kt`, `UpdateChecker.kt`, stream-tiers & thermal back-off (`4723c09`, `eef141a`), dan QDLink video fallback (`feab567`).

---

## 2. Daftar Rekomendasi Fitur Berdasarkan Prioritas & Dampak

### Prioritas P0 — Stabilitas Koneksi & Protokol Inti (Dampak Tertinggi)

#### 2.1. Shizuku Auto-Start Android Auto Head Unit Server (+ 60 FPS & In-App Installer)
- **Masalah yang Diselesaikan**: Pengguna harus membuka Pengaturan Android Auto dan menekan *⋮ → Start head unit server* secara manual setiap kali HP di-reboot atau server mati.
- **Solusi Teknis**:
  - Otomatisasi start/stop `DeveloperHeadUnitNetworkService` saat mobil terhubung dan berhenti setelah kabel dicabut (`STOP_DELAY_MS = 5000`), melalui Shizuku (mode root via service langsung, atau mode shell UID 2000 dengan membuka settings AA dan melakukan tap node UI secara terverifikasi di `HeadUnitUi`) serta `am force-stop` saat disconnect.
  - Opsi 60 FPS untuk Android Auto dan pembaruan APK dalam aplikasi via Shizuku `pm install` atau prompt sistem.
- **Sumber Primer**:
  - `remotes/trabiz0/release-5.6` (commits `00b4f52` s/d `8f071ea`): `app/src/main/kotlin/dev/caraalink/aa/HeadUnitAutoStart.kt`, `HeadUnitUi.kt`, `update/Updater.kt`, dan `CarSession.kt`.
  - Baseline kita saat ini: `app/src/main/kotlin/dev/caraalink/aa/AndroidAutoServer.kt` (hanya mendeteksi port `5277` dan mengirim notifikasi `notifyNeedsTap`).
- **Tingkat Kesulitan Integrasi**: **Sedang** (perlu dependensi `rikka.shizuku`, izin/cek status Shizuku di `SettingsScreen`, dan pengujian stabilitas UI automation lintas versi Android Auto).

#### 2.2. Audio & Mikrofon Native via Protokol CarbitLink (`CarbitAudioTransport`)
- **Masalah yang Diselesaikan**: Saat ini `AaAudioPlayer.kt` (baris 91–93) mengandalkan Bluetooth A2DP/HFP mobil karena framing audio CarbitLink belum diimplementasikan di `main`. Head unit yang tidak punya jalur Bluetooth paralel yang mulus atau mengalami konflik SCO mic akan bermasalah. Selain itu, dokumentasi resmi AOSP menyatakan **AOAv2 USB Audio sudah deprecated sejak Android 8.0**, sehingga jalur audio aplikasi via PXC/CarbitLink menjadi sangat krusial.
- **Solusi Teknis**:
  - Mengimplementasikan Layer 7 Audio PXC hasil analisis statis `libEPSDK.so` (CarbitLink-EasyConnection 6.5.1): `0x10020`/`0x10021` (`handleEnableDownloadPhoneAudio`), `0x20090`/`0x20091` (`sendAudioStart`), `0x60000030` (`sendAudioData` musik PCM 48 kHz stereo), `0x200D0` (`sendAudioStop`), serta perekaman mikrofon `0x200F0`/`0x20100`/`0x10060` (`supportMic=true`) dengan fallback otomatis ke speaker/Bluetooth/mic HP jika head unit tidak mendukung atau timeout.
- **Sumber Primer**:
  - `remotes/minemax/fix/audio-microphone-routing` (commits `2ae56de..aa4cc59`): `CarbitAudioTransport.kt`, `AaCarbitMicCapture.kt`, `AaPcmPlayer.kt`, `AaOutputRoute.kt`, `PxcChannel.kt`, dan `docs/CarbitLink-Protocol.md` (bagian *Layer 7: Audio (experimental)*).
  - Baseline kita: `app/src/main/kotlin/dev/caraalink/aa/AaAudioPlayer.kt` (baris 91–100), `AaMicCapture.kt` (baris 15–60), `docs/CarbitLink-Protocol.md` (baris 204).
  - Dokumentasi resmi AOSP: [Android Open Accessory Protocol 2.0](https://source.android.com/docs/core/interaction/accessories/aoa2) (AOAv2 audio deprecated di Android 8.0).
- **Tingkat Kesulitan Integrasi**: **Tinggi** (protokol bersifat eksperimental di berbagai firmware head unit; wajib bersifat *opt-in* dengan mekanisme fallback ketat agar tidak merusak audio Bluetooth yang sudah stabil).

#### 2.3. Preservasi Multi-Touch Slot dari CarbitLink (`TouchContacts`)
- **Masalah yang Diselesaikan**: Meskipun `AaCarPresentation` sudah mendukung multi-touch, `MirrorControlChannel` di `main` masih membuang field `slot` pada event sentuhan (`bb.short // slot`) dan hanya memanggil `host.onTouch(action, x, y)` (single-touch). Akibatnya gesture pinch-to-zoom/rotate di Google Maps tidak bekerja dari layar head unit CarbitLink.
- **Solusi Teknis**:
  - Membaca `slot` (`0..31`) di `MirrorControlChannel`, menambahkan `TouchContacts` untuk melacak pointer aktif (`ACTION_DOWN`, `ACTION_POINTER_DOWN`, `ACTION_MOVE`, `ACTION_POINTER_UP`, `ACTION_UP`, `ACTION_CANCEL`), dan meneruskannya ke `CarDisplay.dispatchTouch()`.
- **Sumber Primer**:
  - `remotes/minemax/fix/multitouch-gestures` (commit `69826a5`): `video/TouchContacts.kt`, `link/MirrorChannels.kt`, `video/CarDisplay.kt`, dan `video/TouchContactsTest.kt`.
  - Baseline kita: `app/src/main/kotlin/dev/caraalink/link/MirrorChannels.kt` (baris 240–250).
- **Tingkat Kesulitan Integrasi**: **Rendah** (perubahan terisolasi, sudah disertai unit test `TouchContactsTest.kt` dan `MirrorControlChannelTest.kt`).

#### 2.4. Perbaikan Watchdog Handshake & Auto-Stop saat Bluetooth Terputus
- **Masalah yang Diselesaikan**: Watchdog koneksi terkadang memutus handshake yang sebenarnya baru saja selesai, hello berhenti terlalu cepat saat head unit masih booting, dan pencarian wireless terus berjalan di background setelah pengguna mematikan mesin/Bluetooth mobil.
- **Solusi Teknis**:
  - Mencegah connect watchdog membunuh handshake yang sudah selesai, mempertahankan hello saat head unit masih booting, dan menghentikan pencarian wireless saat koneksi Bluetooth mobil terputus.
- **Sumber Primer**:
  - `remotes/zackblackbox/main`: commits `7cbd802` (*Stop the connect watchdog killing finished handshakes*), `927e33f` (*Keep saying hello while the head unit is still booting*), dan `060eae4` (*Give up the search when the car's Bluetooth goes*).
- **Tingkat Kesulitan Integrasi**: **Rendah** (patch kecil pada `UsbLinkForegroundService.kt` dan wireless discovery).

---

### Prioritas P1 — Pengalaman Pengguna (UX), Tampilan & Kontrol In-Car

#### 2.5. Split-Screen Layout & Live SidePanel (Speed, Trip, Waktu Shalat, Turn-by-Turn, Media)
- **Masalah yang Diselesaikan**: Saat ini layar head unit 100% hanya menampilkan Android Auto (atau overlay WebView fullscreen yang menutupi peta). Pengemudi di layar lebar (ultrawide/10"+) tidak bisa melihat info pendamping secara bersamaan.
- **Solusi Teknis**:
  - `SplitLayout` dengan pembagi (*draggable divider*) yang bisa digeser dan di-collapse ke tepi layar.
  - `SidePanel` di sebelah Android Auto yang menampilkan jam, kecepatan & jarak tempuh (`DriveStats`), jadwal shalat offline Kemenag (`PrayerTimes`), navigasi turn-by-turn berikutnya, info lagu + tombol prev/play-pause/next, serta baris shortcut web.
- **Sumber Primer**:
  - `aabridge-xl7` v1.17.1: `video/SplitLayout.kt`, `video/SidePanel.kt`, `car/DriveStats.kt`, `car/PrayerTimes.kt`, `video/WebPanel.kt`, `video/CarKeyboard.kt`.
  - `remotes/ismancode/main` (commit `e122d30`): `video/SplitLayout.kt`, `video/SplitPreviewActivity.kt`, `video/SplitLayoutTest.kt`.
- **Tingkat Kesulitan Integrasi**: **Sedang** (memerlukan penyesuaian `AaCarPresentation.kt` agar bisa me-render `SplitLayout` dan me-resize viewport Android Auto secara dinamis sesuai rasio split).

#### 2.6. Phone Screen Mirroring Mode (dengan `ParkedGuard` Safety)
- **Masalah yang Diselesaikan**: Pengguna sering ingin membuka aplikasi HP tertentu di panel samping head unit yang tidak tersedia di Android Auto maupun WebView (misalnya aplikasi parkir, CCTV rumah, atau pemutar lokal).
- **Solusi Teknis**:
  - `PhoneMirrorView` menggunakan `MediaProjection` → `VirtualDisplay` → `TextureView` di panel kanan `SplitLayout`.
  - Dilengkapi `ParkedGuard` (`ParkedRule`: hanya boleh mulai jika kecepatan GPS < 5 km/h / `1.4f m/s`, dan otomatis berhenti jika > 10 km/h / `2.8f m/s`).
  - **Batasan Android 14+ (API 34+)**: Wajib mendeklarasikan `FOREGROUND_SERVICE_MEDIA_PROJECTION`, memanggil `startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)`, token consent bersifat sekali pakai (*single-use*), dan perubahan ukuran panel wajib memanggil `virtualDisplay.resize(...)` alih-alih `createVirtualDisplay()` ulang.
- **Sumber Primer**:
  - `remotes/ismancode/main` (commit `e122d30`): `mirror/PhoneMirrorView.kt`, `mirror/MediaProjectionHolder.kt`, `mirror/RightPanelPresentation.kt`.
  - `aabridge-xl7` v1.17.1: `phone/ParkedGuard.kt`.
  - Dokumentasi resmi Android: [MediaProjection Android 14 Behavior Changes](https://developer.android.com/about/versions/14/behavior-changes-14#media-projection).
- **Tingkat Kesulitan Integrasi**: **Sedang–Tinggi** (terkait izin runtime `MediaProjection` per sesi di Android 14+ dan manajemen lifecycle `VirtualDisplay`).

#### 2.7. Kustomisasi Tampilan AA (`AaLook`: Skala UI & Koreksi Warna) + `HuSettingsOverlay`
- **Masalah yang Diselesaikan**: Beberapa panel head unit memiliki warna pucat (*washed-out*) atau kontras rendah, dan pengguna sering ingin mengubah ukuran elemen UI Android Auto (Small/Normal/Large/XLarge) atau setting video langsung dari layar mobil tanpa menyentuh HP.
- **Solusi Teknis**:
  - `AaLook`: multiplier DPI (`1.2f` untuk Small hingga `0.72f` untuk XLarge, dibatasi `120..320`), kontrol mode siang/malam (`SUN`, `PHONE`, `DAY`, `NIGHT`), serta `ColorMatrix` 4×5 software untuk brightness, contrast, dan gain R/G/B.
  - `HuSettingsOverlay`: panel semi-transparan di sisi kanan layar HU (dipicu tombol gear) untuk mengubah split, fill mode, dan frame rate langsung dari HU.
- **Sumber Primer**:
  - `aabridge-xl7` v1.17.1: `aa/AaLook.kt` (baris 7–73).
  - `remotes/ismancode/main` (commit `e122d30`): `video/HuSettingsOverlay.kt` (baris 29–223).
- **Tingkat Kesulitan Integrasi**: **Rendah–Sedang**.

#### 2.8. Perintah Suara Media "Halo Awan" (ID & EN)
- **Masalah yang Diselesaikan**: Pada head unit CarbitLink yang tidak meneruskan tombol next/previous setir ke HP, pengemudi harus menyentuh layar untuk ganti lagu.
- **Solusi Teknis**:
  - `VoiceCommands` + `VoiceCommandParser`: mendengarkan wake word (default `"halo awan"`, toleran edit distance ≤ 1 seperti `"awal"`/`"awang"`) dan perintah media (`NEXT`, `PREVIOUS`, `PAUSE`, `PLAY`) dalam Bahasa Indonesia maupun Inggris, dengan balasan TTS sesuai bahasa perintah. Otomatis berhenti/mengalah saat mikrofon Android Auto atau panggilan telepon sedang aktif.
- **Sumber Primer**:
  - `remotes/maspinguin/voice-commands` (commit `d3cc361`): `voice/VoiceCommands.kt`, `voice/VoiceCommandParser.kt`, `voice/VoiceCommandParserTest.kt`.
- **Tingkat Kesulitan Integrasi**: **Sedang** (perlu memastikan `SpeechRecognizer` tidak berbenturan dengan `AaMicCapture` dan konsumsi baterai saat standby).

#### 2.9. Integrasi Radio Internet Indonesia di Launcher Android Auto (`RadioService`)
- **Masalah yang Diselesaikan**: Pengguna yang ingin mendengarkan radio streaming Indonesia langsung dari antarmuka Android Auto tanpa membuka aplikasi pihak ketiga.
- **Solusi Teknis**:
  - `MediaLibraryService` berbasis `androidx.media3` (`ExoPlayer`) yang mengambil daftar stasiun dari Radio Browser API (`RadioBrowserClient`), lengkap dengan favorit, riwayat, genre, dan pencarian. Audio keluar lewat Bluetooth standar seperti aplikasi media lain. *(Catatan: butuh centang "Unknown sources" di Developer Settings Android Auto agar muncul di launcher AA).*
- **Sumber Primer**:
  - `aabridge-xl7` v1.17.1: `radio/RadioService.kt`, `RadioBrowserClient.kt`, `RadioStore.kt`, `RadioStation.kt`.
- **Tingkat Kesulitan Integrasi**: **Sedang** (menambah dependensi `media3-session` / `media3-exoplayer`).

---

### Prioritas P2 — Kemudahan Akses, Izin & Privasi Log

#### 2.10. Quick Settings Tile (`ConnectTileService`) & Pengingat Post-Reboot (`BootReminderReceiver`)
- **Solusi Teknis**:
  - `ConnectTileService`: Tile di Quick Settings Android untuk menyalakan/mematikan koneksi AA-Bridge dengan satu tap.
  - `BootReminderReceiver`: Menerima `ACTION_BOOT_COMPLETED` dan menampilkan notifikasi pengingat untuk membuka AA-Bridge / menyalakan Head Unit Server setelah HP reboot.
- **Sumber Primer**:
  - `aabridge-xl7` v1.17.1: `service/ConnectTileService.kt`, `service/BootReminderReceiver.kt`.
- **Tingkat Kesulitan Integrasi**: **Sangat Rendah** (komponen kecil, mandiri, dan aman).

#### 2.11. Prompt Izin Mikrofon Mid-Session & Re-Promosi Foreground Service
- **Masalah yang Diselesaikan**: Jika pengguna melewatkan izin `RECORD_AUDIO` saat setup awal, perekaman suara AA gagal diam-diam di background.
- **Solusi Teknis**:
  - Menampilkan banner/tombol di `HomeScreen` saat `RECORD_AUDIO` belum diberikan, dan mempromosikan ulang `UsbLinkForegroundService` dengan tipe mikrofon begitu izin diberikan di tengah sesi.
- **Sumber Primer**:
  - `remotes/derohimat/main` (commit `bb72942`): `ui/HomeScreen.kt`, `service/UsbLinkForegroundService.kt`.
- **Tingkat Kesulitan Integrasi**: **Rendah**.

#### 2.12. Penyensoran Identitas Head Unit di Log (`LogRedactor`)
- **Masalah yang Diselesaikan**: Log diagnostik yang dibagikan pengguna ke GitHub/komunitas berisiko membocorkan `HUID`, serial number (`sn`), dan raw hex dump `CLIENT_INFO`.
- **Solusi Teknis**:
  - `LogRedactor.redact()` menyensor field JSON `HUID`, `sn`, `serial*` dan memotong raw socket dump hanya pada 16-byte header sebelum log ditampilkan atau diekspor.
- **Sumber Primer**:
  - `aabridge-xl7` v1.17.1: `diagnostics/LogRedactor.kt` (baris 8–19).
- **Tingkat Kesulitan Integrasi**: **Sangat Rendah** (1 file kecil + integrasi di `DiagnosticLogger` / export ZIP).

---

### Prioritas P3 — Diagnostik Lanjutan, Emulator & Ekspansi Protokol

#### 2.13. Build Diagnostik Khusus (`hu-diagnostics-apk`) & Kalibrasi Touch Grafis
- **Solusi Teknis**: Build flavor/type terpisah (`app-diagnostics.apk`) untuk merekam full RAW binary dump USB/TCP (dibatasi 1/4/8 GiB + reserve 512 MiB), survei kemampuan head unit (`HuWizardActivity`), kalibrasi sentuhan grafis (`clean-interface`), dan skrip decoder Python (`tools/decode_hu_dump.py`, `tools/analyze_hu_capabilities.py`).
- **Sumber Primer**:
  - `remotes/minemax/feat/hu-diagnostics-apk` (s/d commit `e8cc8ab`): `docs/HU_DIAGNOSTICS.md`, `HuDiagnosticsActivity.kt`, `RawHuDump.kt`, `HuWizardActivity.kt`, `tools/decode_hu_dump.py`.
  - `remotes/minemax/feat/clean-interface` (commit `981a948`, `47b4f7b`).
- **Tingkat Kesulitan Integrasi**: **Tinggi** (besar dan kompleks, cocok sebagai build variant terpisah agar tidak membebani APK rilis utama).

#### 2.14. Debug Head-Unit Emulator (`feat/hu-emulator`)
- **Solusi Teknis**: Modul emulator HU CarbitLink standalone di Android dengan koneksi debug ADB/Wi-Fi LAN terautentikasi untuk menguji handshake, video, dan kontrol tanpa harus berada di dalam mobil.
- **Sumber Primer**:
  - `remotes/minemax/feat/hu-emulator` (commits `a7993ed..1e15d2a`).
- **Tingkat Kesulitan Integrasi**: **Sedang–Tinggi** (sangat berguna untuk mempercepat siklus QA/CI internal).

#### 2.15. Dukungan JVCKenwood T-Link (RealVNC Automotive / AAP Bearer) — *Eksperimental*
- **Solusi Teknis**: Implementasi probe AAP bearer (`com.jvckenwood/tlink`, header `v02`, keepalive 1 detik, maksimal transfer 15871 byte) → RFB (VNC) → stream H.264 untuk mobil seperti Toyota Raize 2025 yang hanya memiliki T-Link (tanpa CarbitLink/QDLink).
- **Sumber Primer**:
  - `remotes/tepucuk/raize-tlink-sniffer` (commits `4e3a529..c4c9353`): `diagnostics/TLinkProbe.kt`, `docs/raize-tlink/PROGRESS.md`.
- **Tingkat Kesulitan Integrasi**: **Sangat Tinggi** (masih dalam tahap riset/probe; ada risiko pemeriksaan security/signature VNC Automotive dan whitelist aplikasi head unit).

---

## 3. Ringkasan Rekomendasi Roadmap Implementasi

| Gelombang | Fitur Utama | Dampak | Usaha |
| :--- | :--- | :--- | :--- |
| **Gelombang 1 (Quick Wins & Stabilitas)** | Multi-Touch `TouchContacts` (P0.3), `LogRedactor` (P2.12), `ConnectTileService` + `BootReminderReceiver` (P2.10), Watchdog & BT-stop fixes (P0.4), Mic permission prompt (P2.11) | Tinggi | Rendah |
| **Gelombang 2 (Automasi & UX Utama)** | Shizuku Auto-Start `HeadUnitAutoStart` (P0.1), `SplitLayout` + `SidePanel` + `DriveStats` + `PrayerTimes` (P1.5), `AaLook` + `HuSettingsOverlay` (P1.7) | Sangat Tinggi | Sedang |
| **Gelombang 3 (Ekspansi Kapabilitas)** | `PhoneMirrorView` + `ParkedGuard` (P1.6), `VoiceCommands` "Halo Awan" (P1.8), `CarbitAudioTransport` opt-in (P0.2), `RadioService` (P1.9) | Tinggi | Sedang–Tinggi |
| **Gelombang 4 (Tooling & Riset)** | `hu-emulator` (P3.14), `hu-diagnostics-apk` (P3.13), riset lanjutan T-Link (P3.15) | Strategis | Tinggi |
