# Riset: Mengapa Tombol Setir Prev/Next di Suzuki XL7 (dan Head Unit CarbitLink) Tidak Berfungsi & Solusi Teknisnya

Dokumen ini merangkum investigasi berbasis sumber primer (kode sumber `AA-Bridge`, riwayat git, fork komunitas termasuk `umarashidiqi/aabridge-xl7`, catatan protokol CarbitLink, dan dokumentasi resmi Android/Android Auto) mengenai mengapa tombol setir **Prev/Next** pada head unit Suzuki XL7 (berbasis CarbitLink / EasyConnection) sering tidak berfungsi saat menggunakan `AA-Bridge`, serta opsi *workaround* teknis yang tersedia.

---

## 1. Ringkasan Eksekutif

Ada **dua jalur terpisah** yang menentukan apakah tombol setir Prev/Next bisa mengontrol musik saat proyeksi CarbitLink/Android Auto berjalan:

1. **Jalur A — Protokol CarbitLink (`REQ_SCREEN_EVENT` `evType = 4`) → `CarKeyDispatcher` → Android Auto `InputSource` / `AudioManager`:**
   Kode sudah mendukung penerusan keycode ke Android Auto (`AaSessionProbe.sendKeyEvent`) maupun `AudioManager.dispatchMediaKeyEvent`. Namun pada banyak head unit CarbitLink (termasuk Suzuki XL7), **head unit tidak pernah mengirim event `evType = 4` untuk tombol setir Prev/Next** (hanya `KEY_HOME = 1042` dan `KEY_BACK = 1044` yang terkonfirmasi), atau mengirim kode khusus di luar tabel `CUSTOM_MEDIA_KEYS`.
2. **Jalur B — Bluetooth AVRCP (Jalur Audio & Kontrol Media Bawaan Mobil):**
   Pada head unit Suzuki XL7, tombol setir Prev/Next dikirim ke HP melalui **Bluetooth AVRCP** **hanya ketika sumber audio head unit sedang berada di mode Bluetooth Audio (A2DP)**. Saat mode CarbitLink/mirroring aktif, head unit sering menahan fokus audio lokal atau tidak otomatis mengaktifkan Bluetooth A2DP. Pada repo `AA-Bridge` saat ini, `PxcChannel.sendP2C` sudah ada, tetapi perintah **`ACQUIRE_BT_A2DP` (`0x20210`)**—yang digunakan oleh aplikasi resmi CarbitLink dan sudah diadopsi di fork `aabridge-xl7`—**belum diimplementasikan**.

---

## 2. Jalur A: Penanganan Tombol via Protokol CarbitLink (`REQ_SCREEN_EVENT`)

### 2.1 Alur Kode di `AA-Bridge` Saat Ini

1. **Penerimaan paket dari Head Unit (`MirrorChannels.kt`):**
   - `MirrorControlChannel.handle()` menerima `REQ_SCREEN_EVENT` (`0x20`) ([`MirrorChannels.kt:241-263`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/MirrorChannels.kt#L241-L263)).
   - Payload 10-byte little-endian di-parse menjadi `evType`, `x`, `y`, `slot`, dan `key` (`bb.short.toInt() and 0xFFFF`).
   - Jika `evType == 4`, kode memanggil `host.onKey(key)` ([`MirrorChannels.kt:253`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/MirrorChannels.kt#L253)).
   - Catatan diagnostik: `REQ_SCREEN_EVENT` tidak dicatat ke log kecuali pengaturan `verboseLogging` diaktifkan ([`MirrorChannels.kt:215-220`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/MirrorChannels.kt#L215-L220)).
2. **Routing di `CarSession.kt`:**
   - `CarSession.onKey(key)` mencatat `"car key $key"` ([`CarSession.kt:505`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarSession.kt#L505)).
   - Jika `key` adalah `KEY_HOME` (`1042`) atau `KEY_BACK` (`1044`) ([`MirrorChannels.kt:270-271`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/MirrorChannels.kt#L270-L271)), `closeAa()` dipanggil.
   - Selain kedua kode tersebut, `CarSession` meneruskan `key` ke `CarKeyDispatcher.dispatch(context, logger, key)` ([`CarSession.kt:506-510`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarSession.kt#L506-L510)).
3. **Pemetaan & Pengiriman di `CarKeyDispatcher.kt`:**
   - `CUSTOM_MEDIA_KEYS` ([`CarKeyDispatcher.kt:21-39`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarKeyDispatcher.kt#L21-L39)) memetakan:
     - Kandidat kode EasyConnection: `1045`/`1048` → `KEYCODE_MEDIA_NEXT` (`87`), `1046`/`1049` → `KEYCODE_MEDIA_PREVIOUS` (`88`), `1047`/`1050` → `KEYCODE_MEDIA_PLAY_PAUSE` (`85`).
     - Keycode standar Android & alias: `KEYCODE_MEDIA_NEXT`, `KEYCODE_MEDIA_PREVIOUS`, `KEYCODE_MEDIA_PLAY_PAUSE`, `KEYCODE_MEDIA_PLAY`, `KEYCODE_MEDIA_PAUSE`, `KEYCODE_MEDIA_FAST_FORWARD` → `NEXT`, `KEYCODE_MEDIA_REWIND` → `PREVIOUS`, `KEYCODE_CHANNEL_UP` → `NEXT`, `KEYCODE_CHANNEL_DOWN` → `PREVIOUS`.
   - Jika `mapKeyCode(rawKey)` bernilai `null`, fungsi langsung keluar setelah mencatat `"car key $rawKey: unmapped ..."` ([`CarKeyDispatcher.kt:45-48`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarKeyDispatcher.kt#L45-L48)).
   - Jika terpetakan, `CarKeyDispatcher` mencoba mengirim ke Android Auto terlebih dahulu melalui `AaSessionProbe.active?.sendKeyEvent(androidKey)` ([`CarKeyDispatcher.kt:56-59`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarKeyDispatcher.kt#L56-L59)).
   - Jika `sendKeyEvent` mengembalikan `false`, dilakukan fallback ke `AudioManager.dispatchMediaKeyEvent` dengan event `ACTION_DOWN` dan `ACTION_UP` memakai `SystemClock.uptimeMillis()` ([`CarKeyDispatcher.kt:60-65`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarKeyDispatcher.kt#L60-L65)).
4. **Deklarasi & Pengiriman Keycode di Android Auto (`AaServiceDiscovery.kt` & `AaSessionProbe.kt`):**
   - Commit `982b9e5` (*"fix: XL7 steering media keys via AA InputSource"*) menambahkan `keycodes_supported` pada `InputSourceService` di [`AaServiceDiscovery.kt:317-324`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaServiceDiscovery.kt#L317-L324): `KEYCODE_MEDIA_PLAY_PAUSE`, `KEYCODE_MEDIA_NEXT` (`87`), `KEYCODE_MEDIA_PREVIOUS` (`88`), `KEYCODE_MEDIA_PLAY`, dan `KEYCODE_MEDIA_PAUSE`.
   - Saat phone mengirim `MSG_INPUT_BINDING_REQUEST` pada `CHANNEL_INPUT_SOURCE`, `AaSessionProbe` menandai `inputBound = true` dan membalas `BindingResponse{status=0}` ([`AaSessionProbe.kt:893-897`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaSessionProbe.kt#L893-L897)).
   - `AaSessionProbe.sendKeyEvent(keyCode)` ([`AaSessionProbe.kt:339-362`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaSessionProbe.kt#L339-L362)) mengirim `InputReport{timestamp=1, key_event=4 {keys=1 [{keycode=1, down=2, metastate=3}]}}` pada `CHANNEL_INPUT_SOURCE`.

### 2.2 Mengapa Jalur A Bisa Gagal di Suzuki XL7

1. **Head unit XL7 tidak mengirim `evType = 4` untuk tombol setir media lewat USB/TCP CarbitLink:**
   - Pada head unit OEM seperti Suzuki XL7, tombol setir Prev/Next ditangani oleh MCU/audio manager head unit sendiri (mis. untuk ganti stasiun radio FM atau track Bluetooth AVRCP), bukan diteruskan ke aplikasi mirror CarbitLink.
   - Hal ini dikonfirmasi oleh komentar di [`CarKeys.kt:13-15`](file:///Users/ravi/.gemini/antigravity-cli/brain/5853ec54-f451-4079-956c-00687a0e1899/scratch/aabridge-xl7/app/src/main/kotlin/dev/caraalink/link/CarKeys.kt#L13-L15) pada fork `umarashidiqi/aabridge-xl7`: *"CarbitLink's own codes for these are not known yet; HOME (1042) and BACK (1044) are the only confirmed ones."*
   - Catatan protokol di [`docs/CarbitLink-Protocol.md:164-177`](file:///Users/ravi/Project/AA-Bridge/docs/CarbitLink-Protocol.md#L164-L177) juga mengonfirmasi bahwa pemetaan input/tombol Mirror belum terverifikasi penuh terhadap dekompilasi `net.easyconn`.
2. **Kemungkinan kode mentah berbeda (`unmapped`) atau `evType` berbeda:**
   - Jika XL7 mengirim kode di luar `1045..1050` atau keycode standar Android, `CarKeyDispatcher.mapKeyCode` mengembalikan `null`.
   - Karena `MirrorControlChannel` tidak mencetak `REQ_SCREEN_EVENT` kecuali `verboseLogging` aktif, dan hanya memanggil `onKey` jika `evType == 4`, event dengan `evType` lain hanya muncul jika verbose logging dinyalakan atau `evType !in 1..3`.
3. **Keterbatasan `inputBound` dan `AudioManager.dispatchMediaKeyEvent`:**
   - `AaSessionProbe.sendKeyEvent` mengembalikan `false` bila sesi AA belum selesai melakukan `MSG_INPUT_BINDING_REQUEST` (`inputBound == false`, [`AaSessionProbe.kt:341`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaSessionProbe.kt#L341)).
   - Saat fallback ke `AudioManager.dispatchMediaKeyEvent` ([`CarKeyDispatcher.kt:61-64`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarKeyDispatcher.kt#L61-L64)), `AudioManager` mendelegasikan event ke `MediaSessionService` / `MediaSessionManager` untuk mencari `MediaSession` aktif yang terakhir memutar audio ([Android AOSP / Developer Docs](https://developer.android.com/reference/android/media/AudioManager#dispatchMediaKeyEvent(android.view.KeyEvent))). Jika tidak ada sesi media aktif yang memegang fokus audio media di HP (atau Android Auto sendiri tidak membiarkan kontrol lewat jalur ini ketika sesi playback dikelola berbeda), event tersebut bisa diabaikan oleh sistem.

---

## 3. Jalur B: Bluetooth AVRCP & Interaksi `keepPhoneMusicControl`

### 3.1 Mengapa Head Unit XL7 "Menelan" Tombol Prev/Next

Pada mobil dengan head unit CarbitLink seperti Suzuki XL7, tombol fisik Prev/Next di setir bekerja berdasarkan **sumber audio aktif pada head unit**:
- Jika sumber audio head unit adalah **FM/AM/USB lokal**, tombol Prev/Next langsung dikonsumsi oleh head unit untuk mengganti stasiun/lagu internal dan **tidak pernah dikirim ke HP** via AVRCP maupun CarbitLink.
- Tombol setir Prev/Next hanya dikirim ke HP lewat **Bluetooth AVRCP** ketika head unit berada di sumber **Bluetooth Audio (A2DP)**.

### 3.2 Bukti dari `SteeringTestActivity.kt` dan `keepPhoneMusicControl`

- **`SteeringTestActivity.kt` ([`SteeringTestActivity.kt:22-104`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/settings/SteeringTestActivity.kt#L22-L104)):**
  - Layar diagnostik *Uji tombol setir* sengaja membuat `MediaSession` aktif (`STATE_PLAYING`) dan memutar `AudioTrack` berisi *silence* secara loop agar Android merutekan tombol media Bluetooth (AVRCP) ke aktivitas tersebut.
  - Deskripsinya secara eksplisit menginstruksikan pengguna: *"Coba juga dengan sumber audio head unit di Bluetooth Audio"*, membuktikan bahwa pengembang sebelumnya sudah mendeteksi bahwa masalah utamanya adalah apakah sinyal AVRCP dari HU sampai ke HP.
- **`keepPhoneMusicControl` ([`AppSettings.kt:202-207`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/settings/AppSettings.kt#L202-L207), [`AaServiceDiscovery.kt:435-446`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaServiceDiscovery.kt#L435-L446), commit `3aae44e`):**
  - Default-nya `true`. Saat aktif, `AA-Bridge` **menghilangkan** `CHANNEL_MEDIA_PLAYBACK_STATUS` (field `9`) dan `CHANNEL_MEDIA_BROWSER` (field `11`) dari `ServiceDiscoveryResponse` Android Auto.
  - Tujuannya agar Android Auto tidak mengambil alih sesi AVRCP/kontrol media, sehingga tombol AVRCP Bluetooth tetap langsung masuk ke aplikasi musik di HP (Spotify, YouTube Music, dll.).
  - Catatan: efek samping jika `keepPhoneMusicControl = true` adalah `AaSessionProbe` tidak menerima `CHANNEL_MEDIA_PLAYBACK_STATUS` dari Android Auto.

### 3.3 Temuan Kunci dari `umarashidiqi/aabridge-xl7`: Perintah PXC `ACQUIRE_BT_A2DP` (`0x20210`)

Di repositori pembanding `umarashidiqi/aabridge-xl7` (tag `v1.17.1`), ditemukan mekanisme protokol CarbitLink yang **belum ada di `AA-Bridge` saat ini**:

- **[`aabridge-xl7/PxcChannel.kt:153-159`](file:///Users/ravi/.gemini/antigravity-cli/brain/5853ec54-f451-4079-956c-00687a0e1899/scratch/aabridge-xl7/app/src/main/kotlin/dev/caraalink/link/PxcChannel.kt#L153-L159):**
  Mendefinisikan `const val ACQUIRE_BT_A2DP = 0x20210` (`ECP_P2C_ACQUIRE_BT_A2DP`), dengan payload JSON `{"sendPlayEvent": bool}`. Dokumentasinya menyatakan bahwa aplikasi CarbitLink resmi (`MusicServiceManager`) mengirim perintah ini ke head unit melalui kanal P2C (`0x20000`) setiap kali musik mulai diputar; **dengan Bluetooth sebagai sumber audio, XL7 meneruskan tombol setirnya ke HP lewat AVRCP sementara layar mirror tetap terbuka**.
- **[`aabridge-xl7/CarSession.kt:64-85, 628-631`](file:///Users/ravi/.gemini/antigravity-cli/brain/5853ec54-f451-4079-956c-00687a0e1899/scratch/aabridge-xl7/app/src/main/kotlin/dev/caraalink/link/CarSession.kt#L64-L85):**
  `acquireBluetoothAudio(playing)` dipanggil pada tiga kondisi:
  1. Saat `onDataStreamOpen` (mirror mulai tampil), mengecek `AudioManager.isMusicActive`.
  2. Saat `AudioManager.AudioPlaybackCallback` mendeteksi playback `USAGE_MEDIA` baru dimulai di HP.
  3. Saat `AaReconnectBus.onAaMediaPlaying` dipicu dari `AaSessionProbe.onMediaPlayback` ([`aabridge-xl7/AaSessionProbe.kt:1014-1021`](file:///Users/ravi/.gemini/antigravity-cli/brain/5853ec54-f451-4079-956c-00687a0e1899/scratch/aabridge-xl7/app/src/main/kotlin/dev/caraalink/aa/AaSessionProbe.kt#L1014-L1021)).
- **Status di `AA-Bridge` saat ini:**
  `PxcChannel.sendP2C` sudah tersedia di [`PxcChannel.kt:59-64`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/PxcChannel.kt#L59-L64), tetapi konstanta `0x20210` (`ACQUIRE_BT_A2DP`) dan pemanggilannya di `CarSession.kt` **tidak ada sama sekali** (hanya ada di `aabridge-xl7`). Selain itu, [`docs/CarbitLink-Protocol.md:85-86`](file:///Users/ravi/Project/AA-Bridge/docs/CarbitLink-Protocol.md#L85-L86) juga mencatat pesan C2P `0x00010020` `{"autoChangeToBT":true,...}` yang menunjukkan bahwa head unit memang memiliki logika perpindahan otomatis ke Bluetooth.

---

## 4. Perbandingan Fork Komunitas di Repositori

Hasil inspeksi seluruh remote fork di repositori git ini:

| Fork / Commit | Temuan Terkait Tombol Setir / Media Key / AVRCP |
|---|---|
| `origin/main` (`982b9e5`) | Menambahkan `KEYCODE_MEDIA_NEXT`/`PREVIOUS`/`PLAY`/`PAUSE`/`PLAY_PAUSE` ke `AaServiceDiscovery` (`keycodes_supported`), `AaSessionProbe.sendKeyEvent()` via `CHANNEL_INPUT_SOURCE`, serta `SystemClock.uptimeMillis()` di fallback `AudioManager` pada `CarKeyDispatcher`. |
| `aditianurulhuda/main` (`3aae44e`) | Memperkenalkan `CarKeyDispatcher` (mapping `1045..1050` + keycode standar Android) dan pengaturan `keepPhoneMusicControl` untuk melepas channel media AA agar AVRCP tetap ke app musik HP. |
| `zackblackbox/main` (`c8e226e`, `62c0330`, `0306cf7`) | Menghapus `CarKeys.kt` (sistem *key-learning* dinamis yang menyimpan `car_key_map` untuk belajar kode tombol `evType=4` dari head unit) beserta unit test-nya. |
| `maspinguin/voice-commands` (`d3cc361`) | Menggunakan `AudioManager.dispatchMediaKeyEvent` pada `VoiceCommands.kt:470-477` untuk perintah suara `"halo awan"` (next, previous, pause, play). |
| `umarashidiqi/aabridge-xl7` (`v1.17.1`) | Mengimplementasikan `PxcChannel.ACQUIRE_BT_A2DP` (`0x20210`) + `AudioPlaybackCallback` + `AaReconnectBus.onAaMediaPlaying` agar XL7 berpindah ke BT Audio saat mirror aktif dan mengirim AVRCP; juga mencatat `evType !in 1..3` di `MirrorChannels.kt:278`. |
| `alimorgaan`, `harimayco`, `ismancode`, `minemax`, `trabiz0`, `tepucuk` | Tidak ditemukan perubahan khusus terkait tombol setir, `CarKeyDispatcher`, atau `ACQUIRE_BT_A2DP`. |

---

## 5. Jalur C: Workaround yang Dapat Diimplementasikan di `AA-Bridge`

Berikut urutan *workaround* dari yang paling berdampak langsung hingga langkah diagnostik dan fallback:

### 5.1 Mengirim `ACQUIRE_BT_A2DP` (`0x20210`) lewat `PxcChannel.sendP2C` (Prioritas Tinggi)
- **Mekanisme:** Mengadopsi pendekatan `aabridge-xl7` dengan menambahkan konstanta `ACQUIRE_BT_A2DP = 0x20210` di `PxcChannel.kt` dan mengirim `{"sendPlayEvent": playing}` saat `CarSession.onDataStreamOpen` serta ketika `AudioManager.AudioPlaybackCallback` mendeteksi pemutaran media (`USAGE_MEDIA`) di HP.
- **Alasan Teknis:** Memaksa head unit XL7 masuk ke sumber Bluetooth A2DP sembari mempertahankan tampilan mirror CarbitLink, sehingga tombol setir Prev/Next diteruskan oleh HU ke HP lewat AVRCP.
- **Catatan Interaksi:** Menggunakan `AudioManager.AudioPlaybackCallback` di sisi HP tetap kompatibel dengan `keepPhoneMusicControl = true` (tidak bergantung pada `CHANNEL_MEDIA_PLAYBACK_STATUS` milik AA). Namun jika pengguna memakai mode audio lewat CarbitLink (`AaAudioRoute.CARBIT_EXPERIMENTAL`), pengiriman `ACQUIRE_BT_A2DP` sebaiknya dikondisikan agar tidak bentrok dengan audio PCM CarbitLink.

### 5.2 Logging Diagnostik Raw `REQ_SCREEN_EVENT` & Fitur *Key-Learning*
- **Mekanisme:**
  1. Pada `MirrorChannels.kt:249-255`, log `evType == 4` dan `evType !in 1..3` secara eksplisit (tanpa menunggu `verboseLogging`), misalnya `logger.log("MIRROR screen event type=$evType key=$key x=$x y=$y")`, agar terlihat jelas di log apakah XL7 mengirim paket apapun saat tombol Prev/Next di setir ditekan.
  2. Jika ternyata XL7 mengirim kode mentah di luar `1045..1050`, kita bisa memulihkan mekanisme *key-learning* ala `CarKeys.kt` (commit `c8e226e^`) di menu Pengaturan agar pengguna bisa menekan tombol setir dan memetakan kode mentahnya ke `NEXT` (`87`) / `PREVIOUS` (`88`) / `PLAY_PAUSE` (`85`), atau memetakan ulang tombol lain di HU yang jarang dipakai.

### 5.3 Perbaikan Routing `CarKeyDispatcher` & Opsi Fallback Shizuku `input keyevent 87/88`
- **Mekanisme:**
  - Saat `CarKeyDispatcher.dispatch` menerima kode yang valid:
    - Jika `AaSessionProbe.active?.sendKeyEvent(androidKey)` digunakan, pastikan AA sudah melewati `MSG_INPUT_BINDING_REQUEST` (`inputBound == true`).
    - Jika fallback `AudioManager.dispatchMediaKeyEvent` gagal mengontrol pemutar musik (misalnya karena pembatasan background di beberapa ROM Android), `AA-Bridge` sudah memiliki eksekutor **Shizuku** di [`HeadUnitAutoStart.kt:337-360`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/HeadUnitAutoStart.kt#L337-L360) (`Cmd.Key` + `/system/bin/input -d 0 keyevent <code>`).
    - Menambahkan `MEDIA_NEXT("87")` dan `MEDIA_PREVIOUS("88")` ke `HeadUnitAutoStart.Cmd.Key` memungkinkan eksekusi `input -d 0 keyevent 87` / `88` melalui UID shell/root Shizuku sebagai fallback bila `AudioManager.dispatchMediaKeyEvent` tidak mempan (tentu saja ini hanya membantu **jika** event tombol sudah sampai ke HP lewat CarbitLink `evType=4` atau pemicu lain).

---

## 6. Referensi Sumber Primer

- [`MirrorChannels.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/MirrorChannels.kt#L215-L272) — parsing `REQ_SCREEN_EVENT` (`0x20`), `evType == 4`, `KEY_HOME`/`KEY_BACK`.
- [`CarSession.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarSession.kt#L504-L511) — penanganan `onKey`.
- [`CarKeyDispatcher.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/CarKeyDispatcher.kt#L19-L65) — tabel `CUSTOM_MEDIA_KEYS` dan routing AA `InputSource` vs `AudioManager.dispatchMediaKeyEvent`.
- [`AaSessionProbe.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaSessionProbe.kt#L339-L362) & [baris 893-897](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaSessionProbe.kt#L893-L897) — `sendKeyEvent` (`MSG_INPUT_REPORT`) dan `MSG_INPUT_BINDING_REQUEST`.
- [`AaServiceDiscovery.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaServiceDiscovery.kt#L317-L324) & [baris 435-446](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/AaServiceDiscovery.kt#L435-L446) — `keycodes_supported` dan `keepPhoneMusicControl`.
- [`AppSettings.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/settings/AppSettings.kt#L202-L207) — default `keepPhoneMusicControl = true`.
- [`SteeringTestActivity.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/settings/SteeringTestActivity.kt#L22-L104) — pengujian AVRCP Bluetooth via `MediaSession` + `AudioTrack`.
- [`PxcChannel.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/link/PxcChannel.kt#L59-L64) — `sendP2C` pada kanal `0x20000`.
- [`HeadUnitAutoStart.kt`](file:///Users/ravi/Project/AA-Bridge/app/src/main/kotlin/dev/caraalink/aa/HeadUnitAutoStart.kt#L337-L360) — eksekusi `input -d 0 keyevent` via Shizuku.
- [`docs/CarbitLink-Protocol.md`](file:///Users/ravi/Project/AA-Bridge/docs/CarbitLink-Protocol.md#L85-L86) — pesan PXC `0x00010020` (`autoChangeToBT`) dan status riset input Mirror.
- Commit git lokal: `982b9e5`, `3aae44e`, `c8e226e` (`git show c8e226e^:app/src/main/kotlin/dev/caraalink/settings/CarKeys.kt`), `d3cc361`.
- Fork `umarashidiqi/aabridge-xl7` (`v1.17.1`): [`PxcChannel.kt`](file:///Users/ravi/.gemini/antigravity-cli/brain/5853ec54-f451-4079-956c-00687a0e1899/scratch/aabridge-xl7/app/src/main/kotlin/dev/caraalink/link/PxcChannel.kt#L153-L159), [`CarSession.kt`](file:///Users/ravi/.gemini/antigravity-cli/brain/5853ec54-f451-4079-956c-00687a0e1899/scratch/aabridge-xl7/app/src/main/kotlin/dev/caraalink/link/CarSession.kt#L64-L85), [`CarKeys.kt`](file:///Users/ravi/.gemini/antigravity-cli/brain/5853ec54-f451-4079-956c-00687a0e1899/scratch/aabridge-xl7/app/src/main/kotlin/dev/caraalink/link/CarKeys.kt#L13-L15), [`MirrorChannels.kt`](file:///Users/ravi/.gemini/antigravity-cli/brain/5853ec54-f451-4079-956c-00687a0e1899/scratch/aabridge-xl7/app/src/main/kotlin/dev/caraalink/link/MirrorChannels.kt#L278).
- Dokumentasi resmi Android: [AudioManager.dispatchMediaKeyEvent](https://developer.android.com/reference/android/media/AudioManager#dispatchMediaKeyEvent(android.view.KeyEvent)) & [MediaSessionManager](https://developer.android.com/reference/android/media/session/MediaSessionManager).
