#!/usr/bin/env python3
"""Impor semua APK di flashdisk STB ke katalog STB Store."""
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from apk_info import parse

ROOT = "/storage/FA23-A8AC"
TMP = "/tmp/opencode/apks/current.apk"
BASE = "http://localhost:3000"
TOKEN = "admin123"
SKIP_PACKAGES = {"com.stbstore.client", "com.stbstore.info"}

ADB = "/tmp/opencode/adbdeb/root/usr/lib/android-sdk/platform-tools/adb"
LIB = "/tmp/opencode/adbdeb/root/usr/lib"
ENV = os.environ.copy()
ENV["LD_LIBRARY_PATH"] = f"{LIB}/aarch64-linux-gnu/android:{LIB}/aarch64-linux-gnu"

os.makedirs(os.path.dirname(TMP), exist_ok=True)


def adb(*args, capture=False):
    cmd = [ADB, *args]
    return subprocess.run(
        cmd, env=ENV, check=True,
        stdout=subprocess.PIPE if capture else subprocess.DEVNULL,
        stderr=subprocess.DEVNULL, text=capture,
    )


def request(method, path, body=None, content_type=None):
    data = None
    headers = {"x-admin-token": TOKEN}
    if body is not None:
        if isinstance(body, bytes):
            data = body
        else:
            data = json.dumps(body).encode()
            headers["content-type"] = "application/json"
    if content_type:
        headers["content-type"] = content_type
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=90) as res:
            return res.status, res.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "replace")


def slug(value):
    return re.sub(r"[^a-z0-9-]", "-", value.lower()).strip("-")[:60] or "app"


def clean_name(path):
    name = os.path.basename(path)
    name = re.sub(r"\.apk$", "", name, flags=re.I)
    name = re.sub(r"\s*[\(\[].*?[\)\]]", "", name)
    name = re.sub(r"\s*v?\d+[\.\d]*.*$", "", name)
    name = re.sub(r"[_\-]+", " ", name).strip()
    return (name or slug(path))[:70]


def category(name):
    n = name.lower()
    if any(k in n for k in ("launcher", "app drawer", "launch")):
        return "Launcher"
    if any(k in n for k in ("setting", "orientation", "helper", "faster", "tools")):
        return "Tools"
    return "TV Apps"


def main():
    listed = adb("shell", "find", ROOT, "-type", "f", "-iname", "*.apk", capture=True)
    paths = [p.strip() for p in listed.stdout.splitlines() if p.strip() and "stbstore-v3" not in p]
    print(f"Ditemukan {len(paths)} APK", flush=True)

    best = {}
    gagal = []
    for i, path in enumerate(paths, 1):
        try:
            adb("pull", path, TMP)
            info = parse(TMP)
            pkg = info["package"]
            if pkg in SKIP_PACKAGES:
                continue
            vc = int(info["versionCode"])
            with open(TMP, "rb") as f:
                checksum = hashlib.sha256(f.read()).hexdigest()
            size = os.path.getsize(TMP)
            candidate = {"path": path, "info": info, "vc": vc, "checksum": checksum, "size": size}
            if pkg not in best or vc > best[pkg]["vc"]:
                best[pkg] = candidate
        except Exception as e:
            gagal.append((path, str(e)[:80]))
        if i % 10 == 0:
            print(f"  dibaca {i}/{len(paths)}", flush=True)

    print(f"Lolos {len(best)} package unik, gagal baca {len(gagal)}", flush=True)
    sukses = []
    for pkg, item in sorted(best.items(), key=lambda kv: clean_name(kv[1]["path"]).lower()):
        name = clean_name(item["path"])
        app_id = slug(pkg)
        info = item["info"]
        status, text = request("POST", "/api/apps", {
            "id": app_id,
            "name": name,
            "packageName": pkg,
            "description": f"{name}. Package: {pkg}. Diimpor dari flashdisk STB.",
            "category": category(name),
        })
        if status >= 400:
            print(f"  SKIP app {app_id}: {text[:90]}", flush=True)
            continue
        adb("pull", item["path"], TMP)
        params = urllib.parse.urlencode({
            "version": info["versionName"] or str(item["vc"]),
            "versionCode": item["vc"],
            "fileName": os.path.basename(item["path"]),
            "changelog": "Diimpor dari flashdisk STB.",
        })
        status, text = request(
            "POST", f"/api/apps/{urllib.parse.quote(app_id)}/versions?{params}",
            body=open(TMP, "rb").read(), content_type="application/octet-stream",
        )
        if status >= 400 and status != 409:
            print(f"  SKIP versi {app_id}: {text[:90]}", flush=True)
            continue
        sukses.append((name, pkg, info["versionName"], item["vc"], item["size"]))
        print(f"  OK  {name} | {pkg} | {info['versionName']} ({item['vc']})", flush=True)

    print("\nRINGKASAN", flush=True)
    print(f"Berhasil: {len(sukses)} app", flush=True)
    print(f"Gagal baca: {len(gagal)}", flush=True)
    for path, err in gagal[:15]:
        print(f"  - {os.path.basename(path)}: {err}", flush=True)


if __name__ == "__main__":
    main()
