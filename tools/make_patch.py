#!/usr/bin/env python3
"""Generator patch delta Jarvis (format JVP1) — dipakai Paijo tiap rilis.

  python3 tools/make_patch.py APK_LAMA APK_BARU --from-code 18 --to-code 19 \
      [--out Jarvis-v0.4.5-from18.jvpatch]

Hasil: file .jvpatch + baris metadata siap tempel di body GitHub Release:
  patch: from=18 file=Jarvis-v0.4.5-from18.jvpatch size=N sha256=<patch> targetSha256=<apk baru>

Upload .jvpatch sebagai asset release yang sama dengan APK full. Jarvis di HP
Kyra yang versionCode-nya == from akan unduh patch saja, menerapkan ke APK
terpasang, verifikasi sha256 target (byte-identik, tanda tangan v2 sah),
baru membuka installer. Gagal apa pun -> fallback unduh full otomatis.

Format JVP1: magic | varint baseSize | varint targetSize | baseSha256[32] |
targetSha256[32] | gzip(ops). ops: 'C' varint offset varint len (salin dari
basis) / 'I' varint len bytes (literal). Applier: update/JarvisPatch.kt.

Algoritme: anchor matching — indeks hash jendela 16KB basis tiap 4KB, pindai
target tiap 4KB, cocok diperluas maksimal ke belakang/depan. Wilayah sama
besar (model/asset ~100MB) jadi COPY; yang berubah jadi literal ter-gzip.

Verifikasi mandiri:  python3 tools/make_patch.py --apply APK_LAMA PATCH OUT
"""
import argparse, gzip, hashlib, pathlib, sys

W = 16384        # jendela anchor
STRIDE = 4096    # langkah pindai


def varint(n: int) -> bytes:
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def read_varint(data: bytes, pos: int):
    result = shift = 0
    while True:
        b = data[pos]; pos += 1
        result |= (b & 0x7F) << shift
        if not b & 0x80:
            return result, pos
        shift += 7


def extend(old: bytes, new: bytes, o: int, n: int):
    """Perluas kecocokan (o di old, n di new) maksimal; kembalikan (o,n,len)."""
    # ke belakang, per potongan besar dulu
    back = 0
    while o - back >= 65536 and n - back >= 65536 and \
            old[o - back - 65536:o - back] == new[n - back - 65536:n - back]:
        back += 65536
    while o - back > 0 and n - back > 0 and old[o - back - 1] == new[n - back - 1]:
        back += 1
    o -= back; n -= back
    length = back
    while o + length + 65536 <= len(old) and n + length + 65536 <= len(new) and \
            old[o + length:o + length + 65536] == new[n + length:n + length + 65536]:
        length += 65536
    while o + length < len(old) and n + length < len(new) and \
            old[o + length] == new[n + length]:
        length += 1
    return o, n, length


def make_patch(old: bytes, new: bytes) -> bytes:
    index = {}
    for o in range(0, max(0, len(old) - W + 1), STRIDE):
        index.setdefault(hashlib.sha1(old[o:o + W]).digest(), []).append(o)
    ops = bytearray()
    pos = 0          # posisi di new yang sudah ter-cover ops
    scan = 0
    matches = []     # (new_start, old_start, len)
    while scan + W <= len(new):
        cands = index.get(hashlib.sha1(new[scan:scan + W]).digest())
        best = None
        if cands:
            for o in cands[:8]:
                if old[o:o + W] != new[scan:scan + W]:
                    continue
                eo, en, length = extend(old, new, o, scan)
                if en < pos:      # tumpang tindih wilayah ter-cover: potong
                    cut = pos - en
                    eo += cut; en += cut; length -= cut
                if length >= W and (best is None or length > best[2]):
                    best = (en, eo, length)
        if best:
            matches.append(best)
            pos = best[0] + best[2]
            scan = pos
        else:
            scan += STRIDE
    pos = 0
    for n_start, o_start, length in matches:
        if n_start > pos:
            lit = new[pos:n_start]
            ops += b"I" + varint(len(lit)) + lit
        ops += b"C" + varint(o_start) + varint(length)
        pos = n_start + length
    if pos < len(new):
        lit = new[pos:]
        ops += b"I" + varint(len(lit)) + lit
    header = (b"JVP1" + varint(len(old)) + varint(len(new))
              + hashlib.sha256(old).digest() + hashlib.sha256(new).digest())
    return header + gzip.compress(bytes(ops), compresslevel=9, mtime=0)


def apply_patch(old: bytes, patch: bytes) -> bytes:
    assert patch[:4] == b"JVP1", "magic salah"
    pos = 4
    base_size, pos = read_varint(patch, pos)
    target_size, pos = read_varint(patch, pos)
    base_sha, target_sha = patch[pos:pos + 32], patch[pos + 32:pos + 64]
    pos += 64
    assert len(old) == base_size and hashlib.sha256(old).digest() == base_sha, "basis beda"
    ops = gzip.decompress(patch[pos:])
    out = bytearray(); p = 0
    while p < len(ops):
        tag = chr(ops[p]); p += 1
        if tag == "C":
            off, p = read_varint(ops, p); length, p = read_varint(ops, p)
            out += old[off:off + length]
        elif tag == "I":
            length, p = read_varint(ops, p)
            out += ops[p:p + length]; p += length
        else:
            raise ValueError(f"op tidak dikenal {tag!r}")
    assert len(out) == target_size, "ukuran hasil beda"
    assert hashlib.sha256(bytes(out)).digest() == target_sha, "sha256 hasil beda"
    return bytes(out)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("files", nargs="+")
    ap.add_argument("--from-code", type=int)
    ap.add_argument("--to-code", type=int)
    ap.add_argument("--out")
    ap.add_argument("--apply", action="store_true", help="mode terapkan: BASIS PATCH OUT")
    a = ap.parse_args()
    if a.apply:
        old, patch = pathlib.Path(a.files[0]).read_bytes(), pathlib.Path(a.files[1]).read_bytes()
        out = apply_patch(old, patch)
        pathlib.Path(a.files[2]).write_bytes(out)
        print(f"OK rekonstruksi {len(out)} byte sha256={hashlib.sha256(out).hexdigest()}")
        return
    old = pathlib.Path(a.files[0]).read_bytes()
    new = pathlib.Path(a.files[1]).read_bytes()
    patch = make_patch(old, new)
    # Bukti roundtrip sebelum file ditulis.
    assert apply_patch(old, patch) == new, "roundtrip gagal!"
    name = a.out or f"Jarvis-from{a.from_code}.jvpatch"
    pathlib.Path(name).write_bytes(patch)
    print(f"patch {name}: {len(patch)} byte (full {len(new)} byte, "
          f"{len(patch) * 100 / len(new):.1f}%) roundtrip OK")
    print("Tempel di body release:")
    print(f"patch: from={a.from_code} file={pathlib.Path(name).name} size={len(patch)} "
          f"sha256={hashlib.sha256(patch).hexdigest()} "
          f"targetSha256={hashlib.sha256(new).hexdigest()}")


if __name__ == "__main__":
    main()
