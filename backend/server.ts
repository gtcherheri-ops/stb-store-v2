import { Database } from "bun:sqlite"
import { createHash } from "node:crypto"
import { mkdir, writeFile } from "node:fs/promises"
import { join } from "node:path"

const PORT = Number(process.env.PORT ?? 3000)
const ADMIN_TOKEN = process.env.ADMIN_TOKEN ?? "admin123"
const ROOT = import.meta.dir
const DB_PATH = join(ROOT, "store.db")
const STORAGE = join(ROOT, "storage")

await mkdir(STORAGE, { recursive: true })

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
`)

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

const json = (data: unknown, status = 200) =>
  new Response(JSON.stringify(data, null, 2), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": "*",
    },
  })

const fail = (message: string, status = 400) => json({ error: message }, status)

const isAdmin = (req: Request) =>
  req.headers.get("x-admin-token") === ADMIN_TOKEN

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
          downloadUrl: `/download/${app.id}/${latest.version_code}`,
        }
      : null,
  }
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
          "access-control-allow-methods": "GET,POST,PUT,OPTIONS",
          "access-control-allow-headers": "content-type,x-admin-token",
        },
      })
    }

    if (path === "/admin" || path === "/admin/") {
      return new Response(Bun.file(join(ROOT, "admin.html")), {
        headers: { "content-type": "text/html; charset=utf-8" },
      })
    }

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
         VALUES (?, ?, ?, ?, ?, ?, ?)`,
      ).run(
        body.id,
        body.name,
        body.packageName,
        body.description ?? "",
        body.category ?? "Others",
        body.iconUrl ?? "",
        Date.now(),
      )
      return json({ ok: true, id: body.id }, 201)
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
          .query(
            `SELECT * FROM versions WHERE app_id = ? ORDER BY version_code DESC`,
          )
          .all(versionsMatch[1]) as VersionRow[]
        return json({ data: rows })
      }

      if (req.method === "POST") {
        if (!isAdmin(req)) return fail("Unauthorized", 401)
        const app = db.query("SELECT id FROM apps WHERE id = ?").get(versionsMatch[1])
        if (!app) return fail("App not found", 404)

        const version = url.searchParams.get("version")
        const versionCode = Number(url.searchParams.get("versionCode"))
        const fileName = url.searchParams.get("fileName") ?? "app.apk"
        const changelog = url.searchParams.get("changelog") ?? ""

        if (!version || !Number.isInteger(versionCode) || versionCode <= 0) {
          return fail("version dan versionCode wajib valid")
        }

        const bytes = new Uint8Array(await req.arrayBuffer())
        if (bytes.byteLength === 0) return fail("File kosong")

        const checksum = createHash("sha256").update(bytes).digest("hex")
        const safeName = `${versionCode}-${fileName.replace(/[^a-zA-Z0-9._-]/g, "_")}`
        const dir = join(STORAGE, versionsMatch[1])
        await mkdir(dir, { recursive: true })
        await writeFile(join(dir, safeName), bytes)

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

        return json({ ok: true, version, versionCode, checksum }, 201)
      }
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
        },
      })
    }

    return fail("Not found", 404)
  },
})

console.log(`STB Store backend jalan di http://localhost:${PORT}`)
console.log(`Admin UI: http://localhost:${PORT}/admin (token: ${ADMIN_TOKEN})`)
