# STB Store

App store untuk Android TV / Android box, mirip Mi+ Store: login kode akses, masa aktif, ID perangkat, katalog bertanda tangan, pencarian, pasang aplikasi, dan update otomatis.

## Struktur

```text
stbstore/
├─ backend/
│  ├─ server.ts      # API + admin UI
│  ├─ admin.html     # form app, versi, dan kode akses
│  ├─ store.db       # SQLite (dibuat otomatis)
│  └─ storage/       # file APK versi
└─ android/
   ├─ app/           # client STB Store (Kotlin)
   └─ stbinfo/       # app asli contoh: Info STB
```

## Jalankan backend

```bash
export PATH="$HOME/.bun/bin:$PATH"
cd /home/gtcher/stbstore/backend
bun install
bun run start
```

Buka:
- API: <http://localhost:3000/api/apps>
- Admin: <http://localhost:3000/admin>
- Token admin default: `admin123` (`ADMIN_TOKEN`)
- Katalog secret default: `stbstore-demo-secret` (`CATALOG_SECRET`)

Kode akses yang sudah dibuat: **`STB2026`** — 30 hari, maksimal 2 perangkat.

### Endpoint

| Method | Path | Fungsi |
|---|---|---|
| GET | `/api/apps` | Daftar app + versi terbaru |
| GET | `/api/catalog` | Katalog JSON + header `x-catalog-signature` |
| GET | `/api/apps/:id/manifest` | Manifest update |
| POST | `/api/login` | Login kode akses + daftarkan perangkat |
| GET | `/api/login/status?deviceId=...` | Cek aktif/masa aktif |
| GET | `/api/codes` | Daftar kode + perangkat (admin) |
| POST | `/api/codes` | Buat/ubah kode akses (admin) |
| POST | `/api/apps` | Daftarkan app (admin) |
| POST | `/api/apps/:id/versions?...` | Upload APK (admin) |
| GET | `/download/:id/:versionCode` | Download APK |

Contoh buat kode akses:

```bash
curl -X POST http://localhost:3000/api/codes \
  -H 'content-type: application/json' \
  -H 'x-admin-token: admin123' \
  -d '{"code":"STB2026","days":30,"maxDevices":2,"note":"Langganan"}'
```

## Client Android TV

### APK sudah jadi

Folder: `/home/gtcher/stbstore/apk/`

| File | Fungsi | SHA-256 |
|---|---|---|
| `client-debug.apk` | Client STB Store v2.2 (19 menu ala Mi+ Store, login, katalog, filter, riwayat update, auto update) | `bca612f57c394ef92ee9929a535b4a88bcad016526163e1660b1ddd4cdae0849` |
| `info-stb.apk` | App asli: Info STB v1.3.0 | `2a8a66fa6f0183d73d6bc605f61870fe9c113e32741b977184fc5300033ec94a` |

- Backend tertanam di client: `http://192.168.0.103:3000`
- Kunci tanda-tangan tetap: `android/debug.keystore`
- Install lewat flashdisk atau ADB: `adb install -r apk/client-debug.apk`
- Di B860H V5, `NetworkInterface.getNetworkInterfaces()` mengembalikan `null`. Info STB v1.3 memakai `ConnectivityManager`, jadi IP tampil (`192.168.0.100`).

### Alur client

1. Buka aplikasi → cek `deviceId` (`Settings.Secure.ANDROID_ID`).
2. Kalau belum aktif, tampil layar **Login**: kode akses, info perangkat, tombol **Hubungi ADMIN**.
3. Setelah login, ambil `/api/login/status`; tampil sisa masa aktif.
4. Ambil `/api/catalog`, verifikasi HMAC-SHA256 lewat header `x-catalog-signature`.
5. Tampilkan grid app + pencarian; pilih app untuk melihat detail, versi, changelog, dan tombol **Buka / Unduh-Pasang**.
6. Saat dibuka, cek versi terpasang. Kalau katalog lebih baru → download, verifikasi SHA-256, install lewat `PackageInstaller`.
7. Tombol **Menu** berisi 19 menu: Beranda, Kategori, Semua aplikasi, Aplikasi Saya, Cari aplikasi, Status aplikasi, Pembaruan, Riwayat update, Perangkat Anda, Login dan masa aktif, Update otomatis, Unduh/Pasang banyak, Pasang APK lokal, Hubungkan katalog, Segarkan katalog, Hapus unduhan, Update STB Store, Bantuan dan pengaduan, Tentang.

### Build ulang

Mesin ini tidak punya Android SDK, jadi build lewat GitHub Actions:

1. Buka repo `gtcherheri-ops/stb-store-v2` → tab **Actions**.
2. Pilih **Build STB Store APK** → **Run workflow**, isi `store_url` (mis. `http://192.168.0.103:3000`).
3. Download artifact **`stb-store-apks`** — berisi `app-debug.apk` (client) dan `stbinfo-debug.apk`.

Workflow: `.github/workflows/build-apk.yml`. Alamat server dan secret katalog disuntikkan lewat `STORE_URL` dan `CATALOG_SECRET` → `BuildConfig`.

Build lokal:

```bash
cd /home/gtcher/stbstore/android
./gradlew assembleDebug -PstoreUrl=http://192.168.0.103:3000
```

## Catatan penting

- Update tanpa konfirmasi hanya jika APK di-sign dengan platform key firmware / device owner. Kalau tidak, Android tetap minta konfirmasi.
- Katalog ditandatangani dengan HMAC. Untuk produksi, simpan secret di server dan gunakan kunci publik/private, bukan secret tertanam di client.
- GitHub Actions memakai runner baru tiap build; kunci debug disimpan di repo supaya update antar-build tetap kompatibel.
- LG webOS / Samsung Tizen butuh client terpisah (`.ipk` / `.wgt`), tidak bisa pakai APK.
- Anti-rollback dijaga lewat `UNIQUE(app_id, version_code)` dan client hanya update saat `versionCode` naik.
