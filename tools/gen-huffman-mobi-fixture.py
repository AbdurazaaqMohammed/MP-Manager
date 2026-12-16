"""Generate a Huffman/CDIC-compressed MOBI fixture and validate it with
calibre's independent HuffCDIC decoder before writing it into the repo."""
import struct, sys, types

# --- stub calibre's MobiError import, then exec the real decoder source ---
sys.modules.setdefault("calibre", types.ModuleType("calibre"))
sys.modules.setdefault("calibre.ebooks", types.ModuleType("calibre.ebooks"))
sys.modules.setdefault("calibre.ebooks.mobi", types.ModuleType("calibre.ebooks.mobi"))
errmod = types.ModuleType("calibre.ebooks.mobi.reader")
class MobiError(Exception): pass
errmod.MobiError = MobiError
sys.modules["calibre.ebooks.mobi.reader"] = errmod
# calibre huffcdic imports: from calibre.ebooks.mobi import MobiError  (package attr)
sys.modules["calibre.ebooks.mobi"].MobiError = MobiError

import urllib.request
src = urllib.request.urlopen(
    "https://raw.githubusercontent.com/kovidgoyal/calibre/master/src/calibre/ebooks/mobi/huffcdic.py",
    timeout=60).read().decode()
import collections.abc
ns = {"Sequence": collections.abc.Sequence}
exec(compile(src, "huffcdic.py", "exec"), ns)
HuffReader = ns["HuffReader"]

TEXT = ("<html><body><h1>Huffman Chapter</h1>"
        "<p>Hello huffman world, this text was packed with the Huff CDIC dictionary.</p>"
        "<p>Second paragraph with closing tags and repeated words the the the.</p>"
        "<p>Numbers 0123456789 and punctuation!</p></body></html>")
PHRASE = b"</p>"
raw = TEXT.encode("utf-8")

# Dictionary: 256 single-byte phrases (flag=1 literal) + 1 compressed phrase (flag=0)
N = 257
L = 9  # fixed code length, ceil(log2(257))

def codeword_for_phrase(idx):
    return N - 1 - idx  # descending assignment (decoder indexes from range end)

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

def encode_stream(data: bytes) -> bytes:
    w = BitWriter()
    i = 0
    while i < len(data):
        if data[i:i+4] == PHRASE:
            w.write(codeword_for_phrase(256), L)
            i += 4
        else:
            w.write(codeword_for_phrase(data[i]), L)
            i += 1
    return w.finish()

# Compressed slice for phrase 256: encode its bytes via single-byte phrases.
phrase256_slice = encode_stream(PHRASE)  # careful: encode_stream would use phrase 256 itself!

# Re-encode byte-by-byte explicitly to avoid self-reference:
w = BitWriter()
for b in PHRASE:
    w.write(codeword_for_phrase(b), L)
phrase256_slice = w.finish()

# CDIC record
entries = []
for b in range(256):
    entries.append((bytes([b]), 1))
entries.append((phrase256_slice, 0))

cdic = bytearray()
cdic += b"CDIC" + struct.pack(">III", 0x10, N, 16)  # header len 16, phrases, bits=16
offsets = []
off = 2 * N
for blob, flag in entries:
    offsets.append(off)
    off += 2 + len(blob)
for o in offsets:
    cdic += struct.pack(">H", o)
for blob, flag in entries:
    cdic += struct.pack(">H", len(blob) | (0x8000 if flag else 0))
    cdic += blob
cdic = bytes(cdic)

# HUFF record
huff = bytearray()
huff += b"HUFF" + struct.pack(">III", 0x18, 16, 16 + 256 * 4)
for _ in range(256):
    huff += struct.pack(">I", L)  # codelen=L (9), term=0, maxcode_raw=0; dict2 supplies the range
for c in range(1, 33):
    min_raw = 0xFFFFFF if c < L else 0
    max_raw = (N - 1) if c == L else 0
    huff += struct.pack(">II", min_raw, max_raw)
huff = bytes(huff)

# Text record
text_record = encode_stream(raw)

# MOBI record 0: PalmDOC(16) + MOBI header(264)
rec0 = bytearray(16 + 264)
struct.pack_into(">H", rec0, 0, 17480)          # Huff/CDIC compression
struct.pack_into(">I", rec0, 4, len(raw))       # text length
struct.pack_into(">H", rec0, 8, 1)              # text records
struct.pack_into(">H", rec0, 10, 0xFFFF)        # max section size
struct.pack_into(">H", rec0, 12, 0)             # crypto type
mobi = 16
rec0[mobi:mobi+4] = b"MOBI"
struct.pack_into(">I", rec0, mobi + 4, 264)     # header length
struct.pack_into(">I", rec0, mobi + 8, 2)       # type
struct.pack_into(">I", rec0, mobi + 12, 65001)  # codepage UTF-8 (rec0+0x1C)
struct.pack_into(">I", rec0, mobi + 16, 1)      # unique id
struct.pack_into(">I", rec0, mobi + 20, 6)      # version
struct.pack_into(">I", rec0, mobi + 0x40, 0xFFFFFFFF)  # first_nontext = unset
struct.pack_into(">I", rec0, mobi + 0x60, 2)    # huff_offset (record index)
struct.pack_into(">I", rec0, mobi + 0x64, 2)    # huff_num (HUFF + 1 CDIC)
struct.pack_into(">I", rec0, mobi + 0x68, 0xFFFFFFFF)  # huff_tbl_offset unused
struct.pack_into(">I", rec0, mobi + 0x6C, 0xFFFFFFFF)  # huff_tbl_len unused
struct.pack_into(">I", rec0, mobi + 0x58, 6)    # min_version (rec0+0x68) used by KU gate (>=5)
# header_length >= 0xE4 (264) and traildata flags at rec0+0xF2 = 0 (no trailing data)
struct.pack_into(">H", rec0, 0xC0, 1)           # first content record
struct.pack_into(">H", rec0, 0xC2, 1)           # last content record
rec0 = bytes(rec0)

records = [rec0, text_record, huff, cdic]

# PalmDB header + record info
out = bytearray(78 + 8 * len(records))
name = b"Huffman Book"
out[0:len(name)] = name
struct.pack_into(">H", out, 76, len(records))
offset = len(out)
for i, rec in enumerate(records):
    struct.pack_into(">I", out, 78 + i * 8, offset)
    offset += len(rec)
blob = bytes(out)
for rec in records:
    blob += rec

# --- Validate with calibre's independent decoder ---
reader = HuffReader([huff, cdic])
decoded = reader.unpack(text_record).decode("utf-8")
assert decoded == TEXT, f"MISMATCH:\n{decoded!r}\nvs\n{TEXT!r}"
print("calibre validation OK:", len(decoded), "chars decoded,", len(blob), "byte fixture")

for dest in [r"app/src/test/resources/huffman-sample.mobi",
             r"app/src/androidTest/assets/huffman-sample.mobi"]:
    with open(dest, "wb") as f:
        f.write(blob)
    print("wrote", dest, len(blob))
print("expected text:", TEXT)
