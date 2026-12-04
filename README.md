# GTC*APP*STORE

App store untuk Android TV / Android box, mirip Mi+ Store: login kode akses, masa aktif, ID perangkat, katalog bertanda tangan RSA, pencarian, pasang aplikasi, update otomatis, katalog offline, dan admin dashboard.

## Struktur

```text
stbstore/
├─ backend/
│  ├─ server.ts          # API + admin UI
│  ├─ admin.html         # dashboard app, versi, kode, perangkat, pengaturan
│  ├─ store.db           # SQLite (dibuat otomatis, ignore git)
│  ├─ storage/           # file APK versi (ignore git)
│  └─ keys/
│     ├─ catalog_private.pem  # rahasia server (ignore git)
│     └─ catalog_public.pem   # publik, ditanam di client
└─ android/
   ├─ app/               # client GTC*APP*STORE (Kotlin)
   │  └─ src/main/assets/catalog_public.pem
   └─ stbinfo/           # app asli contoh: Info STB
```

## Jalankan backend

```bash
export PATH="$HOME/.bun/bin:$PATH"
cd /home/gtcher/stbstore/backend
bun install
bun run start
```

Buka:
- API: <http://localhost:3000/api/health>
- Admin: <http://localhost:3000/admin>
- Token admin default: `admin123` (`ADMIN_TOKEN`)
- Kode akses uji: **`STB2026`** — 30 hari, maksimal 2 perangkat

Kunci RSA katalog dibuat otomatis saat backend pertama jalan. Jangan hapus `backend/keys/catalog_private.pem`; kalau hilang, katalog lama tidak bisa diverifikasi client.

### Auto-start backend

Backend dijaga cron user `gtcher` (cron sudah `active`/`enabled`):

```cron
@reboot /home/gtcher/stbstore-backups/ensure-backend.sh >/dev/null 2>&1
* * * * * /home/gtcher/stbstore-backups/ensure-backend.sh >/dev/null 2>&1
```

- `/home/gtcher/stbstore-backups/ensure-backend.sh` cek `http://127.0.0.1:3000/api/health`. Kalau mati atau `apps` turun dari target, script menghentikan proses lama, memulihkan DB, lalu menyalakan backend lagi.
- Backup katalog: `/home/gtcher/stbstore-backups/store.db.bak` (59 app / 87 versi / 20 alert). Backup dibuat setelah `PRAGMA wal_checkpoint(TRUNCATE)` + `VACUUM INTO`, jadi aman dipakai saat mati listrik mendadak.
- Log penjaga: `/home/gtcher/stbstore-backups/watchdog.log`; log server tetap di `backend/server.log`.
- systemd user tidak dipakai karena `loginctl enable-linger gtcher` ditolak (`Access denied`); cron tetap jalan walau belum login.
- Cara matikan sementara: `crontab -e`, hapus dua baris di atas. Cara cek: `crontab -l` dan `curl http://localhost:3000/api/health`.

### Endpoint utama

| Method | Path | Fungsi |
|---|---|---|
| GET | `/api/health` | Cek backend |
| GET | `/api/config` | Nama toko & kontak admin |
| PUT | `/api/config` | Ubah pengaturan (admin) |
| GET | `/api/apps` | Daftar app + versi terbaru |
| GET | `/api/catalog` | Katalog + header `x-catalog-signature` (RSA) |
| GET | `/api/apps/:id/manifest` | Manifest update |
| GET | `/api/apps/:id/versions` | Riwayat versi |
| POST | `/api/login` | Login kode akses + daftar perangkat |
| GET | `/api/login/status?deviceId=...` | Cek aktif/masa aktif |
| GET | `/api/codes` | Daftar kode + perangkat (admin) |
| POST | `/api/codes` | Buat/ubah kode akses (admin) |
| POST | `/api/devices/:id/extend` | Perpanjang masa aktif (admin) |
| POST | `/api/devices/:id/revoke` | Blokir perangkat (admin) |
| POST | `/api/devices/:id/restore` | Aktifkan kembali (admin) |
| POST | `/api/apps` | Daftarkan/ubah app (admin) |
| POST | `/api/apps/import?...` | Kirim APK dari HP/flashdisk; metadata dibaca otomatis, app dibuat bila belum ada (admin) |
| POST | `/api/apps/:id/versions?...` | Upload APK ke app yang sudah ada (admin) |
| GET | `/download/:id/:versionCode` | Download APK |

Contoh perpanjang perangkat 30 hari:

```bash
curl -X POST http://localhost:3000/api/devices/DEVICE_ID/extend \
  -H 'content-type: application/json' \
  -H 'x-admin-token: admin123' \
  -d '{"days":30}'
```

### Kirim APK dari HP / flashdisk

Buka `http://192.168.0.101:3000/admin` dari HP (WiFi yang sama), masukkan token `admin123`, lalu di bagian **1. Kirim APK dari HP / Flashdisk**:

```text
Pilih file APK → isi kategori + catatan update → Kirim ke toko
```

Backend membaca `package`, `versionName`, `versionCode`, dan `label` langsung dari `AndroidManifest.xml` biner memakai `backend/tools/apk_info.py`. App dibuat otomatis bila package belum ada; kalau `versionCode` sudah dipakai, upload ditolak sampai versionCode dinaikkan. Alert update juga dibuat otomatis, sama seperti upload versi biasa.

Contoh curl:

```bash
curl -X POST 'http://192.168.0.101:3000/api/apps/import?category=Tools&changelog=Upload%20dari%20HP&fileName=app.apk' \
  -H 'content-type: application/octet-stream' \
  -H 'x-admin-token: admin123' \
  --data-binary @/path/ke/app.apk
```

## Client Android TV

### APK sudah jadi

Folder: `/home/gtcher/stbstore/apk/`

| File | Fungsi | SHA-256 |
|---|---|---|
| `client-debug.apk` | Client GTC*APP*STORE v6.0 (fallback server lokal + online) | `720cc244767fd02c09bb1d68a1ea8935bb25b8f8408e078194a4e6c31d415154` |
| `GTC-APP-STORE-v6.0.apk` | Client rilis v6.0 (sama, nama file rilis) | `720cc244767fd02c09bb1d68a1ea8935bb25b8f8408e078194a4e6c31d415154` |
| `info-stb.apk` | App asli: Info STB v1.3.0 | `2a8a66fa6f0183d73d6bc605f61870fe9c113e32741b977184fc5300033ec94a` |

- Backend tertanam di client: `http://192.168.0.101:3000`
- ID perangkat: SHA-256 dari `ANDROID_ID + brand + model` (64 karakter)
- Kunci tanda-tangan APK tetap: `android/debug.keystore`
- Install lewat flashdisk atau ADB: `adb install -r apk/client-debug.apk`
- Tombol **PASANG / UPDATE / BUKA** kini membuka installer sistem Android lewat `FileProvider`, bukan `PackageInstaller` langsung, agar dialog konfirmasi TV tampil normal.
- Jika pemasangan ditolak, buka `MENU → Izin pasang APK` atau aktifkan **Sumber tidak dikenal / Unknown sources** di `Setelan → Keamanan/Privasi`. Setting global `install_non_market_apps=1` juga dipakai di B860H V5.
- Di B860H V5, `NetworkInterface.getNetworkInterfaces()` mengembalikan `null`, jadi GTC*APP*STORE memakai `ConnectivityManager.getLinkProperties()` dulu lalu fallback `NetworkInterface`. Menu **Perangkat Anda** kini menampilkan `IP STB: 192.168.0.100` dan alamat toko, jadi Info STB tidak wajib dipasang (app lama tetap boleh dibiarkan).

### Tampilan

- Tema gelap ala Mi+ Store: gradient biru-ungu, panel melengkung, aksen oranye/cyan.
- Sidebar kiri permanen: Beranda, Kategori, Aplikasi Saya, Pembaruan, Riwayat Update, Perangkat, Bantuan.
- Kartu aplikasi berisi ikon asli APK (fallback huruf awal dengan gradasi warna), status berwarna, dan tombol aksi cepat **PASANG / UPDATE / BUKA**.
- Fokus D-pad membesar halus (`stateListAnimator`) dan sidebar menyala saat dipilih.
- Urutan fokus remote: sidebar → MENU → kolom cari → kategori → kartu → tombol aksi. Sebelumnya fokus berhenti di sidebar, jadi tombol kartu tidak bisa dipilih.
- Bar atas dipangkas bertahap: subtitle dihapus, judul 20sp, status satu baris 11sp, tombol Menu 32dp, padding konten 14dp, chip kategori 12sp. Grid aplikasi sekarang mulai lebih tinggi dengan area lebih luas.
- Penanda pembaruan hanya menghitung aplikasi yang **benar-benar terpasang** dan versi katalognya lebih baru. Aplikasi yang belum dipasang tidak lagi ikut terhitung sebagai "pembaruan".
- Bila ada pembaruan, jumlahnya tampil di bar atas, sidebar **Pembaruan (n)**, dan chip **PEMBARUAN (n)**. Warna berubah jingga. Bila tidak ada: "Semua terbaru · 59 di katalog".
- Tombol update otomatis kini benar-benar dihormati; auto-install hanya menyentuh aplikasi yang sudah terpasang.
- Aplikasi yang memunculkan prompt update dari dalam aplikasinya tetap tidak bisa dikenali GTC*APP*STORE jika package-nya belum ada di katalog. Import APK-nya lewat `import_flashdisk.py` agar masuk katalog dan bisa di-update dari toko.
- Server menyimpan **siaran update** di tabel `update_alerts`. Setiap upload versi baru otomatis membuat alert. Admin juga bisa menambah alert manual lewat `POST /api/update-alerts` dengan header `x-admin-token`.
- Client mem polling `GET /api/update-alerts?since=<timestamp>` tiap menit (alarm + saat toko dibuka). Alert hanya ditampilkan jika `version_code` alert lebih baru dari versi yang terpasang di perangkat itu.
- Alert tampil sebagai dialog "Pembaruan tersedia", notifikasi Android (dengan izin `POST_NOTIFICATIONS`), dan penanda **Pembaruan (n)** di sidebar. Alarm dijadwalkan ulang saat boot.
- Contoh kasus: Dopamine TV meminta v1.0.9 (build 13) saat terpasang build 12. APK diambil dari endpoint update resminya, dimasukkan ke katalog, dan alertnya tersebar ke semua client.
- Kartu aplikasi menampilkan tombol **BUKA/PASANG** dan, khusus saat ada versi baru, tombol **UPDATE** di sampingnya. Keduanya bisa dipilih dengan remote; **BUKA** tetap membuka aplikasi, **UPDATE** memasang versi terbaru.
- Pasang APK manual lewat remote: tekan **MENU** → **Pasang APK lokal** → **Pilih file** → arah ke flashdisk/Download → pilih `.apk`. Tombol ini memakai file picker Android (`ACTION_OPEN_DOCUMENT`).
- Kelola APK di server lewat admin: buka daftar app, klik nama app, lalu pada tabel versi pilih **Nonaktifkan** untuk menyembunyikan versi itu, **Aktifkan** untuk memakainya kembali, atau **Hapus APK** untuk menghapus file dan datanya. Client otomatis memakai versi **Aktif** dengan `version_code` tertinggi.
- Endpoint admin terkait: `PATCH /api/apps/:id/versions/:code` dengan `{ "published": true|false }`, `DELETE /api/apps/:id/versions/:code`, dan `DELETE /api/apps/:id`. Semua memakai header `x-admin-token`.
- Bar atas client dipangkas: judul dan info pembaruan digabung dalam satu baris, kolom cari dan chip kategori dipadatkan agar grid aplikasi lebih luas. Teks judul di atas kolom cari kini menampilkan jam dan tanggal hidup (`HH:mm · Sen, 30 Nov 2026`) yang diperbarui tiap 15 detik; brand tetap tampil di sidebar.
- Efek 3D ringan: kartu dan tombol memakai layer-list gradasi + bayangan bawah, teks memakai shadow layer, ikon/logo diberi `elevation`, dan animator fokus menaikkan `elevation` 2dp → 12dp + `translationZ` 0dp → 4dp saat tombol diketuk remote. Chip kategori memakai `category_pill.xml` dengan state fokus orange dan state aktif cyan (`SEMUA` tampil selected di awal). Polehan lanjutan: kolom cari punya glow fokus orange + highlight atas, status pill dan panel login memakai shadow layer, kartu app memakai `app_card_state.xml` (fokus orange, tekan cyan), serta logo sidebar/login diberi `translationZ`.
- Menu **Panduan aktifkan ADB** membuka dialog langkah: tap Build number 7x → aktifkan USB debugging → aktifkan ADB over network port 5555. Tombol **Info perangkat** dan **Opsi dev** membuka `Settings.ACTION_DEVICE_INFO_SETTINGS` / `Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS` dengan fallback ke halaman Settings. Berguna saat STB Xstream tidak menampilkan menu ADB network; update v5.7 bisa diambil lewat server tanpa ADB.
- Menu **Perangkat Anda** kini juga menampilkan `Chipset` (dari `/proc/cpuinfo`, fallback `Build.HARDWARE`), `Board`, `Hardware`, dan `Bootloader`. Dipakai untuk mengidentifikasi STB Xstream yang menu developernya dinonaktifkan vendor, tanpa perlu ADB.
- Ikon kartu aplikasi memakai ikon asli: `PackageManager.getApplicationIcon()` untuk app terpasang, atau `getPackageArchiveInfo()` dari APK yang tersimpan di cache client. Jika keduanya tidak ada, ditampilkan huruf awal dengan gradasi warna.
- Brand aplikasi: `GTC*APP*STORE`. Banner Leanback (`drawable-nodpi/banner.png`, 320x180) dan ikon launcher (`drawable-nodpi/ic_launcher.png`, 512x512) memakai gradien navy-ungu dengan aksen cyan/orange; ikon launcher menampilkan `GTC` besar dan `*APP*STORE` di bawahnya, senada dengan banner. Logo yang sama juga dipakai di header sidebar dan layar login (menggantikan huruf `S` lama). Nama di katalog dan pengaturan admin ikut diganti; package/id tetap `com.stbstore.client` / `stbstore-client` agar update tidak putus.
- Pemulihan katalog: jika app/versi terhapus, data bisa diambil kembali dari snapshot WAL SQLite (`backend/store.db-wal`) dan APK-nya dari cache client di `/data/user/0/com.stbstore.client/files/`. CRC/SHA-256 tiap APK diverifikasi sebelum disalin ke `backend/storage/<app_id>/`.
- Alamat backend tertanam mengikuti IP server saat build; IP saat ini `192.168.0.101`. Kalau IP berubah, build ulang dengan `store_url` baru. Supaya tidak berubah lagi, buat **DHCP reservation** di router untuk MAC server `02:00:00:34:19:01` → `192.168.0.101`.
- Layar login memakai kartu besar dengan logo, status perangkat, dan tombol **Hubungi ADMIN**.

### Alur client

1. Buka aplikasi → cek `deviceId` yang tersimpan.
2. Kalau belum aktif, tampil layar **Login**: kode akses, info perangkat, tombol **Hubungi ADMIN** (kontak diambil dari `/api/config`).
3. Setelah login, ambil `/api/login/status`. Status dicek ulang tiap 60 detik; masa aktif diambil dari server, bukan dari cache lokal.
4. Ambil `/api/catalog`, verifikasi tanda tangan **RSA-2048 / SHA-256** dengan publik-key di `assets/catalog_public.pem`.
5. Simpan katalog + tanda tangan ke `filesDir`. Kalau server mati, katalog tetap dibuka dari cache dengan label **Mode offline**.
6. Tampilkan grid app, kategori, dan pencarian; pilih app untuk melihat versi, ukuran, changelog, dan tombol **Buka / Unduh-Pasang**.
7. Download APK di-cache; kalau checksum SHA-256 cocok, langsung pakai lagi tanpa unduh ulang.
8. Install lewat `PackageInstaller`; hasil install disiarkan ke UI lewat broadcast.
9. Update otomatis jalan saat aplikasi dibuka, bisa dimatikan lewat menu.
10. Tombol **Menu** berisi 20 menu: Beranda, Kategori, Semua aplikasi, Aplikasi Saya, Cari aplikasi, Status aplikasi, Pembaruan, Riwayat update, Perangkat Anda, Login dan masa aktif, Update otomatis, Unduh/Pasang banyak, Pasang APK lokal, Izin pasang APK, Hubungkan katalog, Segarkan katalog, Hapus unduhan, Update GTC*APP*STORE, Bantuan dan pengaduan, Tentang.

### Build ulang

Mesin ini tidak punya Android SDK, jadi build lewat GitHub Actions:

1. Buka repo `gtcherheri-ops/stb-store-v2` → tab **Actions**.
2. Pilih **Build STB Store APK** → **Run workflow**, isi `store_url` (mis. `http://192.168.0.101:3000`). Nama workflow boleh tetap, brand aplikasinya `GTC*APP*STORE`.
3. Download artifact **`stb-store-apks`** — berisi `app-debug.apk` (client) dan `stbinfo-debug.apk`.

Workflow: `.github/workflows/build-apk.yml`. Alamat server disuntikkan lewat `STORE_URL` → `BuildConfig`. Publik-key katalog sudah ikut di asset, jadi tidak perlu secret di GitHub.

Build lokal:

```bash
cd /home/gtcher/stbstore/android
./gradlew assembleDebug -PstoreUrl=http://192.168.0.101:3000
```

### Impor APK dari flashdisk

Semua APK yang ditaruh di flashdisk STB bisa didaftarkan sekaligus:

```bash
python3 backend/tools/apk_info.py /path/ke/app.apk
python3 backend/tools/import_flashdisk.py
```

`apk_info.py` membaca `package`, `versionCode`, dan `versionName` langsung dari `AndroidManifest.xml` biner (tanpa Android SDK). `import_flashdisk.py` membaca semua APK di `/storage/FA23-A8AC`, memilih versi tertinggi per package, lalu daftar + upload ke backend. Paket `com.stbstore.client` dan `com.stbstore.info` dilewati karena sudah ada di katalog.

Hasil impor flashdisk: **57 app unik** masuk katalog. Lima file gagal dibaca karena bukan ZIP / `AndroidManifest.xml` rusak: `boxmovie.apk`, `DramaNova v1.3.21 Mod VIP.apk`, `ADB TV 1.12.apk`, `Developer Tools 2.4.2.apk`, `YouTube 4.31.301.apk`. Setelah entri tanpa file dibersihkan, katalog aktif jadi **21 app / 49 versi**; APK bisa masuk lagi lewat impor/upload admin.

Di client, tekan **MENU → Segarkan katalog**, lalu cari app dan tekan **PASANG**.

### Kontrol manual backend

Backend dijaga cron tiap menit, tetapi bisa dikontrol manual tanpa `systemd`:

```bash
/home/gtcher/stbstore-backups/storectl.sh status     # cek PID, IP, mode
/home/gtcher/stbstore-backups/storectl.sh start      # hidupkan server
/home/gtcher/stbstore-backups/storectl.sh stop       # matikan sekarang (watchdog bisa hidupkan lagi)
/home/gtcher/stbstore-backups/storectl.sh shutdown   # matikan TOTAL sampai start manual
/home/gtcher/stbstore-backups/storectl.sh restart    # stop + start
/home/gtcher/stbstore-backups/storectl.sh url        # cetak alamat admin
```

Matikan semua server:

```bash
/home/gtcher/stbstore-backups/storectl.sh shutdown
```

Hidupkan lagi:

```bash
/home/gtcher/stbstore-backups/storectl.sh start
```

Untuk menghapus app/APK permanen (watchdog jangan memulihkan dari backup):

```bash
/home/gtcher/stbstore-backups/storectl.sh pause
# hapus lewat http://<IP-server>:3000/admin
/home/gtcher/stbstore-backups/storectl.sh sync-backup
/home/gtcher/stbstore-backups/storectl.sh resume
```

`stop` hanya mematikan proses sekarang; cron bisa menghidupkan lagi. `shutdown` membuat flag STOP, jadi watchdog tidak menghidupkan server sampai `start`. `pause` hanya mematikan pemulihan katalog; backend tetap hidup. `sync-backup` menyamakan `store.db.bak` dengan katalog sekarang.

### GTC Launcher X (launcher alternatif)

Modul `android/launcherx` punya dua varian:

- **`full`** → `launcherx-full-debug.apk`: perilaku normal, mendeklarasikan `android.intent.category.HOME`, jadi muncul saat tombol HOME ditekan.
- **`nohome`** → `launcherx-nohome-debug.apk`: **tanpa** kategori HOME. Ini untuk box operator yang menolak memasang APK launcher (pesan "There was a problem parsing the package"), mis. Transvision/TVStorm DM12. Launcher tetap bisa dibuka dan dibawa ke depan oleh **GTC Home Guard**.

Keduanya package `com.gtc.launcherx` dan:
- menampilkan grid app terpasang + tombol **Buka GTC*APP*STORE** dan **Atur HOME**;
- memakai identitas visual yang sama (navy/ungu + cyan/orange);
- tidak root, tidak flash, tidak mengganti `/system`, dan tidak menyimpan private key RSA.

Cara pakai di Xstream SeRu:

1. Pasang `launcherx-debug.apk` lewat flashdisk / GTC*APP*STORE.
2. Tekan tombol **HOME** di remote.
3. Pilih **GTC Launcher X** → **Selalu / Always**.
4. Kalau tidak muncul, buka **Atur HOME** atau `Settings → Apps → launcher lama → Clear defaults`, lalu tekan HOME lagi.

Catatan: ini membuka kunci **tampilan/launcher**, bukan root system. Kalau vendor benar-benar memblokir pemilihan HOME default, satu-satunya jalur tetap FEL/backup eMMC dulu.

Checksum APK `GTC-LAUNCHER-X-v1.1.apk` (v1.1 / versionCode 2, targetSdk 29 untuk Android 10 Xstream):

```text
f91aaa8c09de488d33d9a75cc34a71610fedd0f966ea9e75cc65597062ff9a0a
```


## Catatan penting

- Katalog sekarang **RSA**, bukan HMAC. Client lama (v2.x) harus di-update karena format tanda tangan berubah.
- Private-key katalog hanya ada di backend dan tidak masuk git. Publik-key boleh dibagikan ke client.
- Update tanpa konfirmasi hanya jika APK di-sign dengan platform key firmware / device owner. Kalau tidak, Android tetap minta konfirmasi.
- GitHub Actions memakai runner baru tiap build; kunci debug disimpan di repo supaya update antar-build tetap kompatibel.
- LG webOS / Samsung Tizen butuh client terpisah (`.ipk` / `.wgt`), tidak bisa pakai APK.
- Anti-rollback dijaga lewat `UNIQUE(app_id, version_code)` dan client hanya update saat `versionCode` naik.
- Blokir perangkat di admin membuat status langsung `revoked`; perpanjang masa aktif otomatis membuka blokir.
