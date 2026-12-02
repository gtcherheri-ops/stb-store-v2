#!/usr/bin/env python3
"""Baca package/version dari AndroidManifest.xml biner tanpa Android SDK."""
import json
import sys
import zipfile

UTF8_FLAG = 0x100
RES_STRING_POOL = 0x0001
RES_XML_START_ELEMENT = 0x0102


def u16(data, off):
    return int.from_bytes(data[off:off + 2], "little")


def u32(data, off):
    return int.from_bytes(data[off:off + 4], "little")


def len8(data, off):
    b = data[off]
    if b & 0x80:
        return ((b & 0x7F) << 8) | data[off + 1], off + 2
    return b, off + 1


def len16(data, off):
    v = u16(data, off)
    if v & 0x8000:
        return ((v & 0x7FFF) << 16) | u16(data, off + 2), off + 4
    return v, off + 2


def string_pool(data, off, size):
    count = u32(data, off + 8)
    flags = u32(data, off + 16)
    start = u32(data, off + 20)
    utf8 = bool(flags & UTF8_FLAG)
    base = off + start
    offsets = [u32(data, off + 28 + i * 4) for i in range(count)]
    out = []
    for rel in offsets:
        p = base + rel
        if utf8:
            _, p = len8(data, p)
            n, p = len8(data, p)
            out.append(data[p:p + n].decode("utf-8", "replace"))
        else:
            n, p = len16(data, p)
            out.append(data[p:p + 2 * n].decode("utf-16-le", "replace"))
    return out


def parse(path):
    with zipfile.ZipFile(path) as z:
        data = z.read("AndroidManifest.xml")
    strings = []
    info = {}
    off = 8
    while off + 8 <= len(data):
        kind = u16(data, off)
        chunk_size = u32(data, off + 4)
        if chunk_size < 8 or off + chunk_size > len(data):
            break
        if kind == RES_STRING_POOL:
            strings = string_pool(data, off, chunk_size)
        elif kind == RES_XML_START_ELEMENT and strings:
            ns, name = u32(data, off + 16), u32(data, off + 20)
            attr_start = u16(data, off + 24)
            attr_count = u16(data, off + 28)
            tag = strings[name] if name < len(strings) else ""
            # attributeStart relatif terhadap awal ResXMLTree_attrExt (node + 8)
            p = off + 8 + 8 + attr_start
            for i in range(attr_count):
                q = p + i * 20
                if q + 20 > off + chunk_size:
                    break
                a_ns = u32(data, q)
                a_name = u32(data, q + 4)
                raw = u32(data, q + 8)
                dtype = data[q + 15]
                val = u32(data, q + 16)
                key = strings[a_name] if a_name < len(strings) else ""
                text = ""
                if raw != 0xFFFFFFFF and raw < len(strings):
                    text = strings[raw]
                elif dtype in (0x03, 0x04) and val < len(strings):
                    text = strings[val]
                if tag == "manifest":
                    if key == "package":
                        info["package"] = text
                    elif key == "versionCode":
                        info["versionCode"] = val
                    elif key == "versionName":
                        info["versionName"] = text
                if tag == "application" and key == "label" and not info.get("label"):
                    info["label"] = text
        off += chunk_size
    if not info.get("package"):
        raise ValueError("package tidak ditemukan")
    if not info.get("versionCode"):
        info["versionCode"] = 1
    if not info.get("versionName"):
        info["versionName"] = str(info["versionCode"])
    return info


if __name__ == "__main__":
    try:
        print(json.dumps(parse(sys.argv[1])))
    except Exception as exc:
        print(f"APK tidak valid: {exc}", file=sys.stderr)
        sys.exit(1)
