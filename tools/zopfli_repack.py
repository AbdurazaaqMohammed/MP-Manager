"""Recompress an APK's deflated ZIP entries with zopfli.

Zopfli emits a smaller DEFLATE stream than zlib for the same input, so DEX,
assets and already-deflated native libraries shrink without touching their
bytes. The archive is rebuilt with the same entry order, names, timestamps and
attributes; alignment and signing happen afterwards with zipalign/apksigner.

Usage:
  python tools/zopfli_repack.py <in.apk> <out.apk> [iterations]
"""
import os
import struct
import sys
import zlib
import zipfile

from zopfli import zlib as zopfli_zlib

LOCAL = 0x04034B50
CENTRAL = 0x02014B50
EOCD = 0x06054B50
UTF8_FLAG = 0x0800


def zopfli_raw(data, iterations):
    wrapped = zopfli_zlib.compress(data, numiterations=iterations)
    core = wrapped[2:-4]
    if zlib.decompress(core, -15) != data:
        raise SystemExit('zopfli round-trip failed')
    return core


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    src_path, out_path = sys.argv[1], sys.argv[2]
    iterations = int(sys.argv[3]) if len(sys.argv) > 3 else 5

    src = zipfile.ZipFile(src_path)
    out = open(out_path, 'wb')
    central = []
    saved = 0
    order = src.infolist()

    for index, info in enumerate(order):
        name = info.filename.encode('utf-8')
        data = src.read(info.filename)
        crc = zlib.crc32(data) & 0xFFFFFFFF
        if info.compress_type == zipfile.ZIP_DEFLATED:
            method = 8
            packed = zopfli_raw(data, iterations)
            if len(packed) > info.compress_size:
                # Keep the original unless zopfli actually wins; read the raw
                # stream from the source archive for an exact copy.
                packed = None
        elif info.compress_type == zipfile.ZIP_STORED:
            method = 0
            packed = data
        else:
            raise SystemExit('unsupported method %d for %s' %
                             (info.compress_type, info.filename))

        if packed is None:
            with open(src_path, 'rb') as raw_file:
                raw_file.seek(info.header_offset)
                header = raw_file.read(30)
                name_len, extra_len = struct.unpack_from('<HH', header, 26)
                raw_file.seek(info.header_offset + 30 + name_len + extra_len)
                packed = raw_file.read(info.compress_size)
            method = 8

        if method == 8:
            saved += info.compress_size - len(packed)

        flags = UTF8_FLAG
        offset = out.tell()
        out.write(struct.pack('<IHHHHHIIIHH', LOCAL, 20, flags, method,
                              info.date_time[4] * 32 + info.date_time[5] // 2,
                              (info.date_time[0] - 1980) * 512 +
                              info.date_time[1] * 32 + info.date_time[2],
                              crc, len(packed), len(data), len(name), 0))
        out.write(name)
        out.write(packed)
        central.append(struct.pack(
            '<IHHHHHHIIIHHHHHII', CENTRAL,
            (info.create_system & 0xFF) << 8 | 20, 20, flags, method,
            info.date_time[4] * 32 + info.date_time[5] // 2,
            (info.date_time[0] - 1980) * 512 +
            info.date_time[1] * 32 + info.date_time[2],
            crc, len(packed), len(data), len(name), 0, 0, 0, 0,
            info.external_attr, offset))
        central[-1] += name

        if index % 200 == 0:
            print('packed', index, '/', len(order), flush=True)

    central_offset = out.tell()
    for record in central:
        out.write(record)
    central_size = out.tell() - central_offset
    comment = src.comment or b''
    out.write(struct.pack('<IHHHHIIH', EOCD, 0, 0, len(order), len(order),
                          central_size, central_offset, len(comment)))
    out.write(comment)
    out.close()
    src.close()

    print('written', out_path, os.path.getsize(out_path))
    print('deflate bytes saved', saved)


if __name__ == '__main__':
    main()
