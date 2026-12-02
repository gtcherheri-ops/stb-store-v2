import { Database } from "bun:sqlite"
import {
  createHash,
  generateKeyPairSync,
  randomBytes,
  sign as cryptoSign,
} from "node:crypto"
import { existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs"
import { mkdir, writeFile } from "node:fs/promises"
import { join } from "node:path"

const PORT = Number(process.env.PORT ?? 3000)
const ADMIN_TOKEN = process.env.ADMIN_TOKEN ?? "admin123"
const ROOT = import.meta.dir
const DB_PATH = join(ROOT, "store.db")
const STORAGE = join(ROOT, "storage")
const KEY_DIR = join(ROOT, "keys")
const PRIVATE_KEY_PATH = join(KEY_DIR, "catalog_private.pem")
const PUBLIC_KEY_PATH = join(KEY_DIR, "catalog_public.pem")
const DAY = 86_400_000

await mkdir(STORAGE, { recursive: true })
mkdirSync(KEY_DIR, { recursive: true })

// Kunci katalog dibuat sekali saat backend pertama jalan. Publik-key ditanam di client.
if (!existsSync(PRIVATE_KEY_PATH) || !existsSync(PUBLIC_KEY_PATH)) {
  const { privateKey, publicKey } = generateKeyPairSync("rsa", {
    modulusLength: 2048,
    publicKeyEncoding: { type: "spki", format: "pem" },
    privateKeyEncoding: { type: "pkcs8", format: "pem" },
  })
  writeFileSync(PRIVATE_KEY_PATH, privateKey, { mode: 0o600 })
  writeFileSync(PUBLIC_KEY_PATH, publicKey)
}
const PRIVATE_KEY = readFileSync(PRIVATE_KEY_PATH, "utf8")

const db = new Database(DB_PATH)
db.exec(`
  PRAGMA journal_mode = WAL;

  CREATE TABLE IF NOT EXISTS apps (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    package_name TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    category TEXT NOT NULL DEFAULT 'Others',
    icon_url TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL
  );

  CREATE TABLE IF NOT EXISTS versions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    app_id TEXT NOT NULL,
    version TEXT NOT NULL,
    version_code INTEGER NOT NULL,
    changelog TEXT NOT NULL DEFAULT '',
    file_name TEXT NOT NULL,
    size INTEGER NOT NULL,
    checksum TEXT NOT NULL,
    published INTEGER NOT NULL DEFAULT 1,
    created_at INTEGER NOT NULL,
    UNIQUE (app_id, version_code),
    FOREIGN KEY (app_id) REFERENCES apps(id) ON DELETE CASCADE
  );

  CREATE TABLE IF NOT EXISTS codes (
    code TEXT PRIMARY KEY,
    days INTEGER NOT NULL,
    max_devices INTEGER NOT NULL DEFAULT 1,
    note TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL
  );

  CREATE TABLE IF NOT EXISTS devices (
    device_id TEXT PRIMARY KEY,
    code TEXT NOT NULL,
    model TEXT NOT NULL DEFAULT '',
    android TEXT NOT NULL DEFAULT '',
    activated_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL,
    last_seen INTEGER NOT NULL
  );

  CREATE TABLE IF NOT EXISTS settings (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
  );

  CREATE TABLE IF NOT EXISTS update_alerts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    app_id TEXT NOT NULL,
    name TEXT NOT NULL,
    package_name TEXT NOT NULL,
    version TEXT NOT NULL,
    version_code INTEGER NOT NULL,
    changelog TEXT NOT NULL DEFAULT '',
    published INTEGER NOT NULL DEFAULT 1,
    created_at INTEGER NOT NULL
  );
`)

try {
  db.exec("ALTER TABLE devices ADD COLUMN revoked INTEGER NOT NULL DEFAULT 0")
} catch {
  // Kolom sudah ada.
}

for (const [key, value] of Object.entries({
  storeName: "GTC*APP*STORE",
  adminContact: "Hubungi admin/reseller GTC*APP*STORE Anda.",
  adminTelegram: "",
})) {
  db.query("INSERT OR IGNORE INTO settings (key, value) VALUES (?, ?)").run(key, value)
}

type AppRow = {
  id: string
  name: string
  package_name: string
  description: string
  category: string
  icon_url: string
  created_at: number
}

type VersionRow = {
  id: number
  app_id: string
  version: string
  version_code: number
  changelog: string
  file_name: string
  size: number
  checksum: string
  published: number
  created_at: number
}

type UpdateAlertRow = {
  id: number
  app_id: string
  name: string
  package_name: string
  version: string
  version_code: number
  changelog: string
  created_at: number
}

type CodeRow = { code: string; days: number; max_devices: number; note: string; created_at: number }
type DeviceRow = {
  device_id: string
  code: string
  model: string
  android: string
  activated_at: number
  expires_at: number
  last_seen: number
  revoked: number
}

const json = (data: unknown, status = 200, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify(data, null, 2), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": "*",
      "cache-control": "no-store",
      ...headers,
    },
  })

const fail = (message: string, status = 400) => json({ error: message }, status)
const isAdmin = (req: Request) => req.headers.get("x-admin-token") === ADMIN_TOKEN

function latestVersion(appID: string): VersionRow | undefined {
  return db
    .query(
      `SELECT * FROM versions
       WHERE app_id = ? AND published = 1
       ORDER BY version_code DESC LIMIT 1`,
    )
    .get(appID) as VersionRow | undefined
}

function appWithLatest(app: AppRow) {
  const latest = latestVersion(app.id)
  return {
    ...app,
    latest: latest
      ? {
          version: latest.version,
          versionCode: latest.version_code,
          changelog: latest.changelog,
          size: latest.size,
          checksum: latest.checksum,
          checksumAlgorithm: "sha256",
          downloadUrl: `/download/${app.id}/${latest.version_code}`,
        }
      : null,
  }
}

function signCatalog(body: string) {
  return cryptoSign("sha256", Buffer.from(body), PRIVATE_KEY).toString("base64")
}

function dayLeft(expiresAt: number) {
  return Math.max(0, Math.ceil((expiresAt - Date.now()) / DAY))
}

function deviceView(device: DeviceRow) {
  return {
    ...device,
    active: device.revoked === 0 && device.expires_at > Date.now(),
    daysLeft: device.revoked === 0 ? dayLeft(device.expires_at) : 0,
  }
}

type ApkInfo = {
  package: string
  versionCode: number
  versionName: string
  label: string
}

function parseApk(bytes: Uint8Array): ApkInfo {
  const tmp = join(ROOT, "storage", `.upload-${randomBytes(6).toString("hex")}.apk`)
  writeFileSync(tmp, bytes)
  try {
    const result = Bun.spawnSync(
      ["python3", join(ROOT, "tools", "apk_info.py"), tmp],
      { stdout: "pipe", stderr: "pipe" },
    )
    const text = result.stdout.toString().trim()
    if (result.exitCode !== 0 || !text) {
      throw new Error(result.stderr.toString().trim() || "Gagal membaca APK")
    }
    const info = JSON.parse(text) as Partial<ApkInfo>
    if (!info.package) throw new Error("Package tidak ditemukan di APK")
    const versionCode = Number(info.versionCode)
    if (!Number.isInteger(versionCode) || versionCode <= 0) {
      throw new Error("versionCode tidak valid")
    }
    return {
      package: info.package,
      versionCode,
      versionName: String(info.versionName || versionCode),
      label: String(info.label || ""),
    }
  } finally {
    rmSync(tmp, { force: true })
  }
}

function slugify(value: string, fallback: string) {
  const slug = value
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 48)
  return slug || fallback
}

function guessAppName(fileName: string, packageName: string) {
  const name = fileName
    .replace(/\.apk$/i, "")
    .replace(/^\d+[-_]/, "")
    .replace(/__.*$/, "")
    .replace(/[-_]v?\d+(\.\d+)*.*$/i, "")
    .replace(/_+/g, " ")
    .replace(/\s+/g, " ")
    .trim()
  return name || packageName.split(".").pop() || "app"
}

function publishUpdateAlert(app: AppRow, version: string, versionCode: number, changelog: string) {
  db.query(
    `INSERT INTO update_alerts
     (app_id, name, package_name, version, version_code, changelog, created_at)
     VALUES (?, ?, ?, ?, ?, ?, ?)`,
  ).run(app.id, app.name, app.package_name, version, versionCode, changelog, Date.now())
}

Bun.serve({
  port: PORT,
  async fetch(req) {
    const url = new URL(req.url)
    const path = url.pathname

    if (req.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "access-control-allow-origin": "*",
          "access-control-allow-methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
          "access-control-allow-headers":
            "content-type,x-admin-token,x-catalog-signature,x-catalog-signature-hmac",
        },
      })
    }

    if (path === "/admin" || path === "/admin/") {
      return new Response(Bun.file(join(ROOT, "admin.html")), {
        headers: { "content-type": "text/html; charset=utf-8" },
      })
    }

    if (path === "/api/health" && req.method === "GET") {
      return json({ ok: true, time: Date.now(), apps: (db.query("SELECT COUNT(*) AS n FROM apps").get() as { n: number }).n })
    }

    if (path === "/api/config") {
      if (req.method === "GET") {
        const rows = db.query("SELECT key, value FROM settings").all() as { key: string; value: string }[]
        return json(Object.fromEntries(rows.map((row) => [row.key, row.value])))
      }
      if (req.method === "PUT") {
        if (!isAdmin(req)) return fail("Unauthorized", 401)
        const body = (await req.json().catch(() => null)) as Record<string, string> | null
        for (const key of ["storeName", "adminContact", "adminTelegram"]) {
          if (body && typeof body[key] === "string") {
            db.query("INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")
              .run(key, body[key])
          }
        }
        return json({ ok: true })
      }
    }

    // Admin: kontrol server (start/stop/shutdown/status)
    if (path === "/api/server") {
      if (!isAdmin(req)) return fail("Unauthorized", 401)
      const ctl = "/home/gtcher/stbstore-backups/storectl.sh"
      const action = url.searchParams.get("action") ?? "status"
      const allowed = new Set(["status", "start", "stop", "shutdown", "restart", "url"])
      if (!allowed.has(action)) return fail("Aksi tidak didukung", 400)

      if (action === "shutdown" || action === "stop" || action === "restart") {
        Bun.spawn(["bash", "-lc", `"${ctl}" ${action} >/tmp/gtc-storectl-${action}.log 2>&1`], {
          stdout: "ignore",
          stderr: "ignore",
          stdin: "ignore",
        })
        return json({ ok: true, action, queued: true })
      }

      const r = Bun.spawnSync(["bash", "-lc", `"${ctl}" ${action} 2>&1`], {
        stdout: "pipe",
        stderr: "pipe",
        env: process.env,
      })
      const out = Buffer.from(r.stdout ?? "").toString("utf8") + Buffer.from(r.stderr ?? "").toString("utf8")
      return json({ ok: r.exitCode === 0, action, exitCode: r.exitCode, output: out.trim() })
    }

    // Daftar app + versi terbaru (dipakai admin & kompatibilitas lama)
    if (path === "/api/apps" && req.method === "GET") {
      const apps = db.query("SELECT * FROM apps ORDER BY created_at DESC").all() as AppRow[]
      return json({ data: apps.map(appWithLatest) })
    }

    if (path === "/api/apps" && req.method === "POST") {
      if (!isAdmin(req)) return fail("Unauthorized", 401)
      const body = (await req.json().catch(() => null)) as Record<string, string> | null
      if (!body?.id || !body.name || !body.packageName) {
        return fail("id, name, dan packageName wajib diisi")
      }
      db.query(
        `INSERT INTO apps (id, name, package_name, description, category, icon_url, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(id) DO UPDATE SET
           name = excluded.name, package_name = excluded.package_name,
           description = excluded.description, category = excluded.category,
           icon_url = excluded.icon_url`,
      ).run(
        body.id,
        body.name,
        body.packageName,
        body.description ?? "",
        body.category ?? "Others",
        body.iconUrl ?? "",
        Date.now(),
      )
      return json({ ok: true, id: body.id })
    }

    // Terima APK dari HP/flashdisk: baca metadata, buat app bila belum ada, simpan versi.
    if (path === "/api/apps/import" && req.method === "POST") {
      if (!isAdmin(req)) return fail("Unauthorized", 401)
      const bytes = new Uint8Array(await req.arrayBuffer())
      if (bytes.byteLength === 0) return fail("File kosong")

      let info: ApkInfo
      let forced = false
      try {
        info = parseApk(bytes)
      } catch (error) {
        const message = (error as Error).message || "APK tidak valid"
        const forcePackage = (url.searchParams.get("package") ?? "").trim()
        const forceName = (url.searchParams.get("name") ?? "").trim()
        const forceVersion = (url.searchParams.get("version") ?? "").trim()
        const forceCode = Number(url.searchParams.get("versionCode"))
        if (forcePackage && Number.isInteger(forceCode) && forceCode > 0) {
          info = {
            package: forcePackage,
            versionName: forceVersion || String(forceCode),
            versionCode: forceCode,
            label: forceName || forcePackage.split(".").pop() || forcePackage,
          }
          forced = true
          console.warn(`[import] ${url.searchParams.get("fileName") ?? "apk"}: dipaksa manual (${message})`)
        } else {
          console.error(`[import] ${url.searchParams.get("fileName") ?? "apk"}: ${message}`)
          return fail(
            `${message}. Isi metadata manual (package, nama, versi, versionCode) lalu kirim ulang.`,
            400,
          )
        }
      }

      let app = db.query("SELECT * FROM apps WHERE package_name = ?").get(info.package) as
        | AppRow
        | undefined
      const category = url.searchParams.get("category") || "Tools"
      const description =
        url.searchParams.get("description") || `Diunggah dari HP/flashdisk: ${info.package}`
      const changelog =
        url.searchParams.get("changelog") || `Upload APK ${info.versionName}`
      const fileName = url.searchParams.get("fileName") || `${info.package}-${info.versionCode}.apk`
      let created = false

      if (!app) {
        const guessed = info.label || guessAppName(fileName, info.package)
        const shortName = info.package.split(".").pop() || "app"
        const base = slugify(guessed, slugify(shortName, slugify(info.package, "app")))
        let id = base
        let suffix = 2
        while (db.query("SELECT id FROM apps WHERE id = ?").get(id)) {
          id = `${base}-${suffix++}`
        }
        db.query(
          `INSERT INTO apps (id, name, package_name, description, category, icon_url, created_at)
           VALUES (?, ?, ?, ?, ?, '', ?)`,
        ).run(
          id,
          guessed,
          info.package,
          description,
          category,
          Date.now(),
        )
        app = db.query("SELECT * FROM apps WHERE id = ?").get(id) as AppRow
        created = true
      }

      const exists = db
        .query("SELECT id, file_name FROM versions WHERE app_id = ? AND version_code = ?")
        .get(app.id, info.versionCode) as { id: number; file_name: string } | undefined
      const repair = !!exists && !existsSync(join(STORAGE, app.id, exists.file_name))
      if (exists && !repair) {
        return fail(`Versi ${info.versionCode} sudah ada di app ${app.id}. Naikkan versionCode di APK.`, 409)
      }

      const checksum = createHash("sha256").update(bytes).digest("hex")
      const safeName = `${info.versionCode}-${fileName.replace(/[^a-zA-Z0-9._-]/g, "_")}`
      const dir = join(STORAGE, app.id)
      await mkdir(dir, { recursive: true })
      await writeFile(join(dir, safeName), bytes)

      if (exists) {
        db.query(
          `UPDATE versions SET version = ?, changelog = ?, file_name = ?, size = ?, checksum = ?, created_at = ?
           WHERE app_id = ? AND version_code = ?`,
        ).run(
          info.versionName,
          changelog,
          safeName,
          bytes.byteLength,
          checksum,
          Date.now(),
          app.id,
          info.versionCode,
        )
      } else {
        db.query(
          `INSERT INTO versions
           (app_id, version, version_code, changelog, file_name, size, checksum, created_at)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
        ).run(
          app.id,
          info.versionName,
          info.versionCode,
          changelog,
          safeName,
          bytes.byteLength,
          checksum,
          Date.now(),
        )
      }
      publishUpdateAlert(app, info.versionName, info.versionCode, changelog)

      return json(
        {
          ok: true,
          created,
          repaired: repair,
          id: app.id,
          name: app.name,
          packageName: info.package,
          version: info.versionName,
          versionCode: info.versionCode,
          checksum,
          forced,
        },
        201,
      )
    }

    const manifestMatch = path.match(/^\/api\/apps\/([^/]+)\/manifest$/)
    if (manifestMatch && req.method === "GET") {
      const app = db.query("SELECT * FROM apps WHERE id = ?").get(manifestMatch[1]) as
        | AppRow
        | undefined
      if (!app) return fail("App not found", 404)
      const latest = latestVersion(app.id)
      if (!latest) return fail("No published version", 404)
      return json({
        packageName: app.package_name,
        version: latest.version,
        versionCode: latest.version_code,
        changelog: latest.changelog,
        size: latest.size,
        checksum: latest.checksum,
        checksumAlgorithm: "sha256",
        downloadUrl: `/download/${app.id}/${latest.version_code}`,
      })
    }

    const versionsMatch = path.match(/^\/api\/apps\/([^/]+)\/versions$/)
    if (versionsMatch) {
      if (req.method === "GET") {
        const rows = db
          .query(`SELECT * FROM versions WHERE app_id = ? ORDER BY version_code DESC`)
          .all(versionsMatch[1]) as VersionRow[]
        return json({ data: rows })
      }

      if (req.method === "POST") {
        if (!isAdmin(req)) return fail("Unauthorized", 401)
        const app = db.query("SELECT * FROM apps WHERE id = ?").get(versionsMatch[1]) as
          | AppRow
          | undefined
        if (!app) return fail("App not found", 404)

        const fileName = url.searchParams.get("fileName") ?? "app.apk"
        const changelog = url.searchParams.get("changelog") ?? ""

        const bytes = new Uint8Array(await req.arrayBuffer())
        if (bytes.byteLength === 0) return fail("File kosong")

        let info: ApkInfo
        try {
          info = parseApk(bytes)
        } catch (error) {
          const message = (error as Error).message || "APK tidak valid"
          console.error(`[upload] ${versionsMatch[1]}/${fileName}: ${message}`)
          return fail(message, 400)
        }
        if (info.package !== app.package_name) {
          return fail(
            `APK ini package ${info.package}, bukan ${app.package_name}. Pilih app yang benar atau pakai Import APK.`,
          )
        }

        const version = (url.searchParams.get("version") ?? "").trim() || info.versionName
        const requestedCode = Number(url.searchParams.get("versionCode"))
        const versionCode =
          Number.isInteger(requestedCode) && requestedCode > 0 ? requestedCode : info.versionCode

        if (!version || !Number.isInteger(versionCode) || versionCode <= 0) {
          return fail("version dan versionCode wajib valid")
        }
        const exists = db
          .query("SELECT id, file_name FROM versions WHERE app_id = ? AND version_code = ?")
          .get(versionsMatch[1], versionCode) as { id: number; file_name: string } | undefined
        const repair = !!exists && !existsSync(join(STORAGE, versionsMatch[1], exists.file_name))
        if (exists && !repair) return fail("versionCode sudah dipakai. Naikkan nomornya.", 409)

        const checksum = createHash("sha256").update(bytes).digest("hex")
        const safeName = `${versionCode}-${fileName.replace(/[^a-zA-Z0-9._-]/g, "_")}`
        const dir = join(STORAGE, versionsMatch[1])
        await mkdir(dir, { recursive: true })
        await writeFile(join(dir, safeName), bytes)

        if (exists) {
          db.query(
            `UPDATE versions SET version = ?, changelog = ?, file_name = ?, size = ?, checksum = ?, created_at = ?
             WHERE app_id = ? AND version_code = ?`,
          ).run(
            version,
            changelog,
            safeName,
            bytes.byteLength,
            checksum,
            Date.now(),
            versionsMatch[1],
            versionCode,
          )
        } else {
          db.query(
            `INSERT INTO versions
             (app_id, version, version_code, changelog, file_name, size, checksum, created_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?)`,
          ).run(
            versionsMatch[1],
            version,
            versionCode,
            changelog,
            safeName,
            bytes.byteLength,
            checksum,
            Date.now(),
          )
        }
        publishUpdateAlert(app, version, versionCode, changelog)

        return json({ ok: true, version, versionCode, checksum, repaired: repair }, 201)
      }
    }

    // Kelola versi: aktif/nonaktifkan atau hapus APK dari server.
    const versionActionMatch = path.match(/^\/api\/apps\/([^/]+)\/versions\/(\d+)$/)
    if (versionActionMatch) {
      const appID = versionActionMatch[1]
      const versionCode = Number(versionActionMatch[2])

      if (req.method === "PATCH") {
        if (!isAdmin(req)) return fail("Unauthorized", 401)
        const body = (await req.json().catch(() => null)) as { published?: boolean } | null
        const published = body?.published ? 1 : 0
        const row = db
          .query("SELECT id FROM versions WHERE app_id = ? AND version_code = ?")
          .get(appID, versionCode)
        if (!row) return fail("Version not found", 404)
        db.query("UPDATE versions SET published = ? WHERE app_id = ? AND version_code = ?")
          .run(published, appID, versionCode)
        db.query("UPDATE update_alerts SET published = ? WHERE app_id = ? AND version_code = ?")
          .run(published, appID, versionCode)
        return json({ ok: true, versionCode, published })
      }

      if (req.method === "DELETE") {
        if (!isAdmin(req)) return fail("Unauthorized", 401)
        const row = db
          .query("SELECT file_name FROM versions WHERE app_id = ? AND version_code = ?")
          .get(appID, versionCode) as { file_name: string } | undefined
        if (!row) return fail("Version not found", 404)
        try {
          rmSync(join(STORAGE, appID, row.file_name), { force: true })
        } catch {
          // File sudah tidak ada.
        }
        db.query("DELETE FROM versions WHERE app_id = ? AND version_code = ?").run(appID, versionCode)
        db.query("DELETE FROM update_alerts WHERE app_id = ? AND version_code = ?").run(appID, versionCode)
        return json({ ok: true, versionCode, deleted: true })
      }
    }

    const appDeleteMatch = path.match(/^\/api\/apps\/([^/]+)$/)
    if (appDeleteMatch && req.method === "DELETE") {
      if (!isAdmin(req)) return fail("Unauthorized", 401)
      const appID = appDeleteMatch[1]
      const app = db.query("SELECT id FROM apps WHERE id = ?").get(appID)
      if (!app) return fail("App not found", 404)
      db.query("DELETE FROM versions WHERE app_id = ?").run(appID)
      db.query("DELETE FROM update_alerts WHERE app_id = ?").run(appID)
      db.query("DELETE FROM apps WHERE id = ?").run(appID)
      try {
        rmSync(join(STORAGE, appID), { recursive: true, force: true })
      } catch {
        // Folder sudah tidak ada.
      }
      return json({ ok: true, deleted: true })
    }

    const downloadMatch = path.match(/^\/download\/([^/]+)\/(\d+)$/)
    if (downloadMatch && req.method === "GET") {
      const row = db
        .query(
          `SELECT file_name, version FROM versions
           WHERE app_id = ? AND version_code = ? AND published = 1`,
        )
        .get(downloadMatch[1], Number(downloadMatch[2])) as
        | { file_name: string; version: string }
        | undefined
      if (!row) return fail("Version not found", 404)
      return new Response(Bun.file(join(STORAGE, downloadMatch[1], row.file_name)), {
        headers: {
          "content-type": "application/vnd.android.package-archive",
          "content-disposition": `attachment; filename="${row.file_name}"`,
          "access-control-allow-origin": "*",
          "cache-control": "no-store",
        },
      })
    }

    // Katalog bertanda tangan RSA-2048/SHA-256.
    if (path === "/api/catalog" && req.method === "GET") {
      const apps = db.query("SELECT * FROM apps ORDER BY created_at DESC").all() as AppRow[]
      const body = JSON.stringify({
        generatedAt: Date.now(),
        apps: apps.map(appWithLatest),
      })
      return new Response(body, {
        headers: {
          "content-type": "application/json; charset=utf-8",
          "access-control-allow-origin": "*",
          "cache-control": "no-store",
          "x-catalog-signature": signCatalog(body),
        },
      })
    }

    // Siaran update: client mengambil alert sejak timestamp terakhir yang disimpan.
    if (path === "/api/update-alerts") {
      if (req.method === "GET") {
        const since = Number(url.searchParams.get("since") ?? 0) || 0
        const rows = db
          .query(
            `SELECT * FROM update_alerts
             WHERE created_at > ? AND published = 1
             ORDER BY created_at DESC LIMIT 50`,
          )
          .all(since) as UpdateAlertRow[]
        return json({
          data: rows,
          serverTime: Date.now(),
        })
      }

      if (req.method === "POST") {
        if (!isAdmin(req)) return fail("Unauthorized", 401)
        const body = (await req.json().catch(() => null)) as Record<string, unknown> | null
        const appID = String(body?.appId ?? "")
        const app = db.query("SELECT * FROM apps WHERE id = ?").get(appID) as AppRow | undefined
        if (!app) return fail("App not found", 404)
        const version = String(body?.version ?? "").trim()
        const versionCode = Number(body?.versionCode)
        if (!version || !Number.isInteger(versionCode) || versionCode <= 0) {
          return fail("version dan versionCode wajib valid")
        }
        publishUpdateAlert(app, version, versionCode, String(body?.changelog ?? ""))
        return json({ ok: true }, 201)
      }
    }

    if (path === "/api/login" && req.method === "POST") {
      const body = (await req.json().catch(() => null)) as Record<string, string> | null
      const code = (body?.code ?? "").trim().toUpperCase()
      const deviceId = (body?.deviceId ?? "").trim()
      if (!code || !deviceId) return fail("Kode dan ID perangkat wajib diisi")

      const access = db.query("SELECT * FROM codes WHERE code = ?").get(code) as CodeRow | undefined
      if (!access) return fail("Kode akses tidak valid", 403)

      let device = db.query("SELECT * FROM devices WHERE device_id = ?").get(deviceId) as
        | DeviceRow
        | undefined

      if (device?.revoked === 1) return fail("Akses perangkat ini diblokir. Hubungi ADMIN.", 403)

      if (device && device.code === code) {
        db.query(
          `UPDATE devices SET model = ?, android = ?, last_seen = ? WHERE device_id = ?`,
        ).run(body?.model ?? "", body?.android ?? "", Date.now(), deviceId)
        device = db.query("SELECT * FROM devices WHERE device_id = ?").get(deviceId) as DeviceRow
        if (device.expires_at <= Date.now()) {
          return fail("Masa aktif telah berakhir. Hubungi ADMIN untuk perpanjangan.", 403)
        }
        return json({
          ok: true,
          active: true,
          expiresAt: device.expires_at,
          daysLeft: dayLeft(device.expires_at),
        })
      }

      const used = (
        db
          .query(
            "SELECT COUNT(*) AS n FROM devices WHERE code = ? AND revoked = 0 AND expires_at > ?",
          )
          .get(code, Date.now()) as { n: number }
      ).n
      if (used >= access.max_devices) {
        return fail("Kode sudah mencapai batas perangkat. Hubungi ADMIN.", 403)
      }

      const expiresAt = Date.now() + access.days * DAY
      db.query(
        `INSERT INTO devices
         (device_id, code, model, android, activated_at, expires_at, last_seen, revoked)
         VALUES (?, ?, ?, ?, ?, ?, ?, 0)
         ON CONFLICT(device_id) DO UPDATE SET
           code = excluded.code, model = excluded.model, android = excluded.android,
           activated_at = excluded.activated_at, expires_at = excluded.expires_at,
           last_seen = excluded.last_seen, revoked = 0`,
      ).run(deviceId, code, body?.model ?? "", body?.android ?? "", Date.now(), expiresAt, Date.now())

      return json({ ok: true, active: true, expiresAt, daysLeft: access.days }, 201)
    }

    if (path === "/api/login/status" && req.method === "GET") {
      const deviceId = url.searchParams.get("deviceId") ?? ""
      const device = db.query("SELECT * FROM devices WHERE device_id = ?").get(deviceId) as
        | DeviceRow
        | undefined
      if (!device) return json({ active: false, reason: "not_registered", daysLeft: 0 })
      if (device.revoked === 1) return json({ active: false, reason: "revoked", daysLeft: 0 })
      const active = device.expires_at > Date.now()
      if (active) {
        db.query("UPDATE devices SET last_seen = ? WHERE device_id = ?").run(Date.now(), deviceId)
        device.last_seen = Date.now()
      }
      return json({
        active,
        reason: active ? "ok" : "expired",
        expiresAt: device.expires_at,
        daysLeft: dayLeft(device.expires_at),
        model: device.model,
        android: device.android,
        ...deviceView(device),
      })
    }

    // Admin: kelola kode akses & perangkat
    if (path === "/api/codes" && req.method === "GET") {
      if (!isAdmin(req)) return fail("Unauthorized", 401)
      const codes = db.query("SELECT * FROM codes ORDER BY created_at DESC").all() as CodeRow[]
      const devices = db.query("SELECT * FROM devices ORDER BY last_seen DESC").all() as DeviceRow[]
      return json({
        data: codes.map((code) => ({
          ...code,
          devices: devices.filter((device) => device.code === code.code).map(deviceView),
        })),
      })
    }

    if (path === "/api/codes" && req.method === "POST") {
      if (!isAdmin(req)) return fail("Unauthorized", 401)
      const body = (await req.json().catch(() => null)) as Record<string, string | number> | null
      const code = String(body?.code ?? "").trim().toUpperCase() ||
        `STB-${randomBytes(3).toString("hex").toUpperCase()}`
      const days = Number(body?.days ?? 30)
      const maxDevices = Number(body?.maxDevices ?? 1)
      if (!Number.isInteger(days) || days <= 0) return fail("days wajib valid")
      db.query(
        `INSERT INTO codes (code, days, max_devices, note, created_at)
         VALUES (?, ?, ?, ?, ?)
         ON CONFLICT(code) DO UPDATE SET days = excluded.days,
           max_devices = excluded.max_devices, note = excluded.note`,
      ).run(
        code,
        days,
        Number.isInteger(maxDevices) && maxDevices > 0 ? maxDevices : 1,
        String(body?.note ?? ""),
        Date.now(),
      )
      return json({ ok: true, code })
    }

    const deviceActionMatch = path.match(/^\/api\/devices\/([^/]+)\/(extend|revoke|restore)$/)
    if (deviceActionMatch && req.method === "POST") {
      if (!isAdmin(req)) return fail("Unauthorized", 401)
      const deviceId = deviceActionMatch[1]
      const action = deviceActionMatch[2]
      const device = db.query("SELECT * FROM devices WHERE device_id = ?").get(deviceId) as
        | DeviceRow
        | undefined
      if (!device) return fail("Perangkat tidak ditemukan", 404)

      if (action === "extend") {
        const body = (await req.json().catch(() => null)) as { days?: number } | null
        const days = Number(body?.days ?? 30)
        if (!Number.isInteger(days) || days <= 0) return fail("days wajib valid")
        const next = Math.max(Date.now(), device.expires_at) + days * DAY
        db.query("UPDATE devices SET expires_at = ?, revoked = 0 WHERE device_id = ?").run(next, deviceId)
        return json({ ok: true, expiresAt: next, daysLeft: dayLeft(next) })
      }

      if (action === "revoke") {
        db.query("UPDATE devices SET revoked = 1, expires_at = ? WHERE device_id = ?").run(Date.now(), deviceId)
        return json({ ok: true, revoked: true })
      }

      db.query("UPDATE devices SET revoked = 0 WHERE device_id = ?").run(deviceId)
      return json({ ok: true, revoked: false })
    }

    return fail("Not found", 404)
  },
})

console.log(`GTC*APP*STORE backend jalan di http://localhost:${PORT}`)
console.log(`Admin UI: http://localhost:${PORT}/admin (token: ${ADMIN_TOKEN})`)
console.log(`Katalog ditandatangani RSA; publik-key: ${PUBLIC_KEY_PATH}`)
