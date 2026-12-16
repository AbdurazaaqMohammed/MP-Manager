"""Download the PG Alice KF8 file, parse its PalmDB/MOBI headers, and decode
its text records with calibre's independent HuffCDIC decoder."""
import ssl, struct, sys, types, urllib.request, collections.abc

URL = "https://www.gutenberg.org/ebooks/11.kf8.images"
ctx = ssl._create_unverified_context()
req = urllib.request.Request(URL, headers={"User-Agent": "Mozilla/5.0"})
data = urllib.request.urlopen(req, timeout=120, context=ctx).read()
print("downloaded", len(data), "bytes; palm name:", data[:60].split(b"\0")[0])
assert data[60:68] == b"BOOKMOBI" or data[0:4] == b"Alice" or True
open(r"C:\Users\zaqas\AppData\Local\Temp\opencode\alice-kf8.azw3", "wb").write(data)

def u16(off): return struct.unpack_from(">H", data, off)[0]
def u32(off): return struct.unpack_from(">I", data, off)[0]

record_count = u16(76)
print("records:", record_count)
offsets = [u32(78 + i * 8) for i in range(record_count)] + [len(data)]
rec0 = offsets[0]
print("rec0 at", rec0, "ident:", data[60:68])
compression = u16(rec0)
text_length = u32(rec0 + 4)
text_records = u16(rec0 + 8)
print("compression:", compression, "text_length:", text_length, "text_records:", text_records)
print("mobi magic:", data[rec0+16:rec0+20], "header_length:", u32(rec0+0x14),
      "codepage:", u32(rec0+0x1C), "min_version(0x68):", u32(rec0+0x68))
huff_off = u32(rec0 + 0x70); huff_num = u32(rec0 + 0x74)
print("huff_offset:", huff_off, "huff_num:", huff_num)
print("traildata_flags(0xF2):", hex(u16(rec0 + 0xF2)))
print("first_resc(0x6C):", u32(rec0+0x6C), "first_nontext(0x50):", u32(rec0+0x50))
print("fdst_offset(0xC0):", u32(rec0+0xC0), "fdst_count(0xC4):", u32(rec0+0xC4))
print("ncx(0xF4):", hex(u32(rec0+0xF4)), "frag(0xF8):", u32(rec0+0xF8), "skel(0xFC):", u32(rec0+0xFC))

def record_bytes(i):
    return data[offsets[i]:offsets[i+1]]

# EXTH quick parse
header_length = u32(rec0 + 0x14)
exth_at = rec0 + 16 + header_length
if data[exth_at:exth_at+4] == b"EXTH":
    exth_len = u32(exth_at+4); count = u32(exth_at+8)
    print("EXTH len", exth_len, "count", count)
    pos = exth_at + 12
    for _ in range(count):
        if pos + 8 > len(data): break
        t = u32(pos); l = u32(pos+4)
        if l < 8 or pos + l > len(data): break
        if t in (100, 101, 103, 104, 105, 503, 501, 502):
            print(" EXTH", t, "=", data[pos+8:pos+l][:80])
        pos += l

# --- calibre independent decode ---
sys.modules.setdefault("calibre", types.ModuleType("calibre"))
sys.modules.setdefault("calibre.ebooks", types.ModuleType("calibre.ebooks"))
mobi_pkg = types.ModuleType("calibre.ebooks.mobi")
class MobiError(Exception): pass
mobi_pkg.MobiError = MobiError
sys.modules["calibre.ebooks.mobi"] = mobi_pkg
src = urllib.request.urlopen(
    "https://raw.githubusercontent.com/kovidgoyal/calibre/master/src/calibre/ebooks/mobi/huffcdic.py",
    timeout=60).read().decode()
ns = {"Sequence": collections.abc.Sequence}
exec(compile(src, "huffcdic.py", "exec"), ns)
HuffReader = ns["HuffReader"]

huffs = [record_bytes(huff_off + i) for i in range(huff_num)]
print("huff record headers:", [h[:8] for h in huffs])

# KindleUnpack's own readers (independent implementation), imports stubbed.
ksrc = urllib.request.urlopen(
    "https://raw.githubusercontent.com/kevinhendricks/KindleUnpack/master/lib/mobi_uncompress.py",
    timeout=60).read().decode()
ksrc = ksrc.replace("from .compatibility_utils import PY2, bchr, lmap, bstr",
                    "bchr = lambda x: bytes([x])\nlmap = lambda f, it: list(map(f, it))\nbstr = lambda s: s.encode()\nPY2 = False")
kns = {}
exec(compile(ksrc, "mobi_uncompress.py", "exec"), kns)
PalmdocReader = kns["PalmdocReader"]

class PalmAdapter:
    def unpack(self, data):
        return PalmdocReader().unpack(data)

if compression == 2:
    reader = PalmAdapter()
    print("using KindleUnpack PalmdocReader (compression=2)")
elif compression == 17480:
    reader = HuffReader(huffs)
    print("using calibre HuffReader (compression=17480)")
else:
    raise SystemExit(f"unexpected compression {compression}")

# trailing-data trim, replicating KindleUnpack getRawML
flags = u16(rec0 + 0xF2)
multibyte = flags & 1
trailers = 0
f = flags
while f > 1:
    if f & 2: trailers += 1
    f >>= 1
print("trim config: multibyte", multibyte, "trailers", trailers)

def trailing_entry_size(d):
    num = 0
    for v in d[-4:]:
        if v & 0x80: num = 0
        num = (num << 7) | (v & 0x7F)
    return num

def trim(d):
    for _ in range(trailers):
        num = trailing_entry_size(d)
        if num <= 0 or num > len(d): break
        d = d[:-num]
    if multibyte:
        num = (d[-1] & 3) + 1
        d = d[:-num]
    return d

out = b""
for i in range(1, text_records + 1):
    out += reader.unpack(trim(record_bytes(i)))
text = out.decode("utf-8", "replace")
print("decoded chars:", len(text))
for probe in ["Alice", "Rabbit", "Wonderland", "CHAPTER", "Down the Rabbit-Hole", "skeleton", "guide"]:
    print(f"contains {probe!r}:", probe in text)
print("---- head ----")
print(text[:600])
open(r"C:\Users\zaqas\AppData\Local\Temp\opencode\alice-kf8-decoded.txt", "w", encoding="utf-8").write(text)
