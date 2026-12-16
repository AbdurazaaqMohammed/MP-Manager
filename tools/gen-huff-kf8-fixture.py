"""Generate a Huff/CDIC-compressed KF8 fixture from the real Alice KF8 file.

Reads app/src/test/resources/alice-kf8.azw3 (Project Gutenberg, public
domain), decodes its PalmDOC text records with KindleUnpack's independent
PalmdocReader, re-encodes the identical byte stream as Huff/CDIC text
records (257-phrase dictionary: 256 byte phrases + one recursive phrase),
copies the FDST record verbatim (ranges still valid: same stream), patches
the record-0 header fields for the new layout, and validates the result
byte-exact with BOTH calibre's and KindleUnpack's HuffCDIC decoders.

Writes alice-huff-kf8.azw3 into the unit-test resources and androidTest
assets. Run from the repo root: python tools/gen-huff-kf8-fixture.py
"""
import collections.abc
import struct
import sys
import types
import urllib.request

SRC = r"app/src/test/resources/alice-kf8.azw3"


def u16(data, off):
    return struct.unpack_from(">H", data, off)[0]


def u32(data, off):
    return struct.unpack_from(">I", data, off)[0]


def put_u16(buf, off, value):
    struct.pack_into(">H", buf, off, value)


def put_u32(buf, off, value):
    struct.pack_into(">I", buf, off, value)


def fetch(url):
    return urllib.request.urlopen(url, timeout=120).read().decode()


def load_calibre_huff():
    sys.modules.setdefault("calibre", types.ModuleType("calibre"))
    sys.modules.setdefault("calibre.ebooks", types.ModuleType("calibre.ebooks"))
    pkg = types.ModuleType("calibre.ebooks.mobi")

    class MobiError(Exception):
        pass

    pkg.MobiError = MobiError
    sys.modules["calibre.ebooks.mobi"] = pkg
    src = fetch("https://raw.githubusercontent.com/kovidgoyal/calibre/master/src/calibre/ebooks/mobi/huffcdic.py")
    ns = {"Sequence": collections.abc.Sequence}
    exec(compile(src, "huffcdic.py", "exec"), ns)
    return ns["HuffReader"]


def load_kindleunpack():
    src = fetch("https://raw.githubusercontent.com/kevinhendricks/KindleUnpack/master/lib/mobi_uncompress.py")
    src = src.replace("from .compatibility_utils import PY2, bchr, lmap, bstr",
                      "bchr = lambda x: bytes([x])\nlmap = lambda f, it: list(map(f, it))\n"
                      "bstr = lambda s: s.encode()\nPY2 = False")
    ns = {}
    exec(compile(src, "mobi_uncompress.py", "exec"), ns)
    return ns


def records_of(data):
    count = u16(data, 76)
    offsets = [u32(data, 78 + i * 8) for i in range(count)] + [len(data)]
    return count, offsets


def trailing_trim(chunk, trailers, multibyte):
    def entry_size(d):
        num = 0
        for v in d[-4:]:
            if v & 0x80:
                num = 0
            num = (num << 7) | (v & 0x7F)
        return num

    for _ in range(trailers):
        n = entry_size(chunk)
        if 0 < n <= len(chunk):
            chunk = chunk[:-n]
    if multibyte:
        chunk = chunk[:-(chunk[-1] & 3) - 1]
    return chunk


def decode_palm_source(data, palmdoc_reader):
    count, offsets = records_of(data)
    rec0 = offsets[0]
    text_records = u16(data, rec0 + 8)
    flags = u16(data, rec0 + 0xF2)
    multibyte = flags & 1
    trailers = 0
    f = flags
    while f > 1:
        if f & 2:
            trailers += 1
        f >>= 1
    out = b""
    for i in range(1, text_records + 1):
        chunk = trailing_trim(data[offsets[i]:offsets[i + 1]], trailers, multibyte)
        out += palmdoc_reader.unpack(chunk)
    return rec0, out


# ---- Huff/CDIC encoder (fixed-length codes over byte phrases) ----

PHRASE = b"</p>"
N = 257
L = 9


def codeword(idx):
    return N - 1 - idx


class BitWriter:
    def __init__(self):
        self.bytes = bytearray()
        self.acc = 0
        self.nbits = 0

    def write(self, value, length):
        for shift in range(length - 1, -1, -1):
            self.acc = (self.acc << 1) | ((value >> shift) & 1)
            self.nbits += 1
            if self.nbits == 8:
                self.bytes.append(self.acc)
                self.acc = 0
                self.nbits = 0

    def finish(self):
        if self.nbits:
            self.bytes.append(self.acc << (8 - self.nbits))
        return bytes(self.bytes)


def encode_chunk(data: bytes) -> bytes:
    w = BitWriter()
    i = 0
    while i < len(data):
        if data[i:i + 4] == PHRASE:
            w.write(codeword(256), L)
            i += 4
        else:
            w.write(codeword(data[i]), L)
            i += 1
    return w.finish()


def build_cdic():
    w = BitWriter()
    for b in PHRASE:
        w.write(codeword(b), L)
    phrase_slice = w.finish()
    entries = [(bytes([b]), 1) for b in range(256)] + [(phrase_slice, 0)]
    cdic = bytearray()
    cdic += b"CDIC" + struct.pack(">III", 0x10, N, 16)
    offsets = []
    off = 2 * N
    for blob, _flag in entries:
        offsets.append(off)
        off += 2 + len(blob)
    for o in offsets:
        cdic += struct.pack(">H", o)
    for blob, flag in entries:
        cdic += struct.pack(">H", len(blob) | (0x8000 if flag else 0))
        cdic += blob
    return bytes(cdic)


def build_huff():
    huff = bytearray()
    huff += b"HUFF" + struct.pack(">III", 0x18, 16, 16 + 256 * 4)
    for _ in range(256):
        huff += struct.pack(">I", L)
    for c in range(1, 33):
        min_raw = 0xFFFFFF if c < L else 0
        max_raw = (N - 1) if c == L else 0
        huff += struct.pack(">II", min_raw, max_raw)
    return bytes(huff)


def main():
    data = open(SRC, "rb").read()
    ku = load_kindleunpack()
    rec0, raw = decode_palm_source(data, ku["PalmdocReader"]())
    print("source stream bytes:", len(raw))
    assert raw[:4] == b"<?xm" or b"Alice" in raw[:20000]

    count, offsets = records_of(data)
    fdst_index = u32(data, rec0 + 0xC0)
    fdst = data[offsets[fdst_index]:offsets[fdst_index + 1]]
    assert fdst[:4] == b"FDST"
    # Clone the FULL record 0 (PalmDOC + MOBI header + EXTH + title), then patch.
    new_rec0 = bytearray(data[rec0:offsets[1]])

    chunks = [raw[i:i + 32768] for i in range(0, len(raw), 32768)]
    text_records = [encode_chunk(c) for c in chunks]
    huff = build_huff()
    cdic = build_cdic()
    total_records = 1 + len(text_records) + 2 + 1  # header + text + huff+cdic + fdst
    huff_index = 1 + len(text_records)
    fdst_new_index = huff_index + 2

    put_u16(new_rec0, 0, 17480)                       # Huff/CDIC compression
    put_u32(new_rec0, 4, len(raw))                    # text length
    put_u16(new_rec0, 8, len(text_records))           # text records
    put_u16(new_rec0, 10, max(len(r) for r in text_records))
    put_u32(new_rec0, 0x70, huff_index)               # huff_offset (rec0-relative fields)
    put_u32(new_rec0, 0x74, 2)                        # huff_num
    put_u32(new_rec0, 0x50, huff_index)               # first_nontext
    put_u32(new_rec0, 0x6C, huff_index)               # first_resc
    put_u32(new_rec0, 0xC0, fdst_new_index)           # fdst_offset
    # fdst_count (0xC4) unchanged from source (5)
    put_u32(new_rec0, 0xF4, 0xFFFFFFFF)               # ncx unset
    put_u32(new_rec0, 0xF8, 0xFFFFFFFF)               # frag unset
    put_u32(new_rec0, 0xFC, 0xFFFFFFFF)               # skel unset
    put_u32(new_rec0, 0x104, 0xFFFFFFFF)              # guide unset
    put_u16(new_rec0, 0xF2, 0)                        # traildata flags: none

    # Append the source image records (kindle:embed targets) after FDST.
    first_resc_src = u32(data, rec0 + 0x6C)
    image_records = []
    for idx in range(first_resc_src, first_resc_src + 2):
        image_records.append(data[offsets[idx]:offsets[idx + 1]])
    put_u32(new_rec0, 0x6C, fdst_new_index + 1)  # first_resc -> appended images

    records = [bytes(new_rec0)] + text_records + [huff, cdic, fdst] + image_records
    assert len(records) == total_records + 2

    out = bytearray(78 + 8 * len(records))
    out[0:78] = data[0:78]
    put_u16(out, 76, len(records))
    offset = len(out)
    for i, rec in enumerate(records):
        put_u32(out, 78 + i * 8, offset)
        offset += len(rec)
    blob = bytes(out)
    for rec in records:
        blob += rec

    # Validate with both independent Huff/CDIC decoders.
    calibre_reader = load_calibre_huff()([huff, cdic])
    ku_reader = ku["HuffcdicReader"]()
    ku_reader.loadHuff(huff)
    ku_reader.loadCdic(cdic)
    decoded_calibre = b"".join(calibre_reader.unpack(r) for r in text_records)
    decoded_ku = b"".join(ku_reader.unpack(r) for r in text_records)
    assert decoded_calibre == raw, "calibre decode mismatch"
    assert decoded_ku == raw, "KindleUnpack decode mismatch"
    print("both independent decoders reproduce the %d-byte stream" % len(raw))

    for dest in [r"app/src/test/resources/alice-huff-kf8.azw3",
                 r"app/src/androidTest/assets/alice-huff-kf8.azw3"]:
        with open(dest, "wb") as f:
            f.write(blob)
        print("wrote", dest, len(blob))


if __name__ == "__main__":
    main()
