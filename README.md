# STB Store

App store kecil untuk Android TV / Android box, lengkap dengan backend, admin upload, dan client yang bisa cek + install update otomatis.

## Struktur

```text
stbstore/
├─ backend/
│  ├─ server.ts      # API + admin UI
│  ├─ admin.html     # form upload
│  ├─ store.db       # SQLite (dibuat otomatis)
│  └─ storage/       # file APK versi
└─ android/
   └─ app/           # project Android TV (Kotlin)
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
- Token default: `admin123` (ganti dengan `ADMIN_TOKEN=...`)

### Endpoint

| Method | Path | Fungsi |
|---|---|---|
| GET | `/api/apps` | Daftar app + versi terbaru |
| GET | `/api/apps/:id/manifest` | Manifest update |
| GET | `/api/apps/:id/versions` | Riwayat versi |
| POST | `/api/apps` | Daftarkan app (admin) |
| POST | `/api/apps/:id/versions?...` | Upload APK (admin) |
| GET | `/download/:id/:versionCode` | Download APK |

Contoh upload manual:

```bash
curl -X POST 'http://localhost:3000/api/apps/demo-app/versions?version=1.0.1&versionCode=2&fileName=demo.apk' \
  -H 'x-admin-token: admin123' \
  -H 'content-type: application/octet-stream' \
  --data-binary @demo.apk
```

## Client Android TV

### APK sudah jadi

Hasil build ada di folder `/home/gtcher/stbstore/apk/`:

| File | Fungsi | Ukuran | SHA-256 |
|---|---|---|---|
| `client-debug.apk` | Client STB Store (katalog + update otomatis) | 1,6 MB | `322cef58337a0524c64f3204c2bb01addcabcdf3416fe5c9517a3aa1cde99427` |
| `info-stb.apk` | App asli: Info STB | 799 KB | `1db32475837264b9562a3bf394524ca907af1bf68974b276733e64c3831470dc` |

- Alamat backend tertanam di client: `http://192.168.0.103:3000`
- `Info STB` sudah terdaftar di store sebagai `info-stb` v1.0.0, package `com.stbstore.info`. Dummy `demo-app` sudah dihapus.
- Cara install: pindahkan APK ke flashdisk, lalu buka lewat file manager di Android box/TV.
- Backend harus menyala supaya daftar app muncul. Jalankan seperti di bagian **Jalankan backend**.

Mesin ini tidak punya Android SDK, jadi APK di-build otomatis lewat GitHub Actions. Ada dua cara kalau mau build ulang:

### Cara paling gampang: GitHub Actions (gratis)

1. Upload folder `/home/gtcher/stbstore` ke repository GitHub baru.
2. Buka tab **Actions** → **Build STB Store APK** → **Run workflow**.
3. Isi `store_url`, mis. `http://192.168.1.10:3000`.
4. Setelah selesai, download artifact `stb-store-debug` → isinya `app-debug.apk`.

Workflow-nya ada di `.github/workflows/build-apk.yml`. Alamat server diambil dari `STORE_URL` saat build, lewat `BuildConfig.STORE_URL`.

### Cara lokal

1. Pasang Android Studio.
2. Buka folder `/home/gtcher/stbstore/android`.
3. Tunggu Gradle sync.
4. Jalankan ke Android TV / box.

Untuk lokal, ubah alamat server dengan:

```bash
./gradlew assembleDebug -PstoreUrl=http://192.168.1.10:3000
```

Alur client:
- Ambil daftar app dari `/api/apps`.
- Saat app dipilih, ambil `/manifest`.
- Bandingkan `versionCode` dengan versi terpasang.
- Download + verifikasi SHA-256.
- Install lewat `PackageInstaller`.

## Catatan penting

- Update **benar-benar tanpa konfirmasi** hanya jika APK client di-sign dengan platform key firmware / device owner. Kalau tidak, sistem akan muncul konfirmasi install.
- Untuk produksi: pakai HTTPS, ganti `ADMIN_TOKEN`, dan verifikasi signature APK (bukan cuma checksum).
- LG webOS dan Samsung Tizen butuh project client terpisah (`.ipk` / `.wgt`), tidak bisa pakai APK.
- Anti-rollback sudah dijaga lewat `UNIQUE(app_id, version_code)` dan client hanya update kalau `versionCode` naik.
