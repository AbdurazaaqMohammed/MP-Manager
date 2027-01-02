// HexEditorActivity chunk/mods virtual content model: index, splice, read paths, nibble input. Bodies move verbatim from HexEditorActivity.
package io.github.abdu.ui.editor.hex;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class HexEditorContentModelOps {

    private HexEditorContentModelOps() {
    }

    /** Rebuilds the cumulative chunk index and the virtual size. */
    static void rebuildIndex(HexEditorActivity host) {
        host.chunkStarts = new long[host.chunks.size()];
        long acc = 0;
        for (int i = 0; i < host.chunks.size(); i++) {
            host.chunkStarts[i] = acc;
            acc += host.chunks.get(i).length;
        }
        host.size = acc;
        host.viewport.resize(host.size);
    }

    /** Resets the content view to the original file (open / after save / revert). */
    static void resetChunks(HexEditorActivity host) {
        host.chunks.clear();
        host.mods.clear();
        host.structural = false;
        host.size = host.originalSize;
        if (host.size > 0) host.chunks.add(new Chunk(0, host.size));
        rebuildIndex(host);
    }

    /** Index of the chunk containing {@code vpos} (or the last chunk when at the end). */
    static int findChunkIndex(HexEditorActivity host, long vpos) {
        int lo = 0, hi = host.chunkStarts.length - 1, ans = 0;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (host.chunkStarts[mid] <= vpos) {
                ans = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return ans;
    }

    static Chunk sliceChunk(HexEditorActivity host, Chunk c, long from, long len) {
        if (c.memory) {
            Chunk slice = new Chunk(c.data);
            slice.dataOffset = c.dataOffset + (int) from;
            slice.length = len;
            return slice;
        }
        return new Chunk(c.origOffset + from, len);
    }

    /** Splits the chunk containing {@code vpos} so a splice can start/end there. */
    static void splitAt(HexEditorActivity host, long vpos) {
        if (vpos <= 0 || vpos >= host.size || host.chunks.isEmpty()) return;
        int idx = findChunkIndex(host, vpos);
        if (idx >= host.chunks.size()) return;
        Chunk c = host.chunks.get(idx);
        long off = vpos - host.chunkStarts[idx];
        if (off <= 0 || off >= c.length) return;
        Chunk right = sliceChunk(host, c, off, c.length - off);
        c.length = off;
        host.chunks.add(idx + 1, right);
        rebuildIndex(host);
    }

    static void applyDeleteChunks(HexEditorActivity host, long pos, long end) {
        if (end <= pos || pos >= host.size) return;
        end = Math.min(end, host.size);
        splitAt(host, pos);
        splitAt(host, end);
        List<Chunk> out = new ArrayList<>(host.chunks.size());
        long start = 0;
        for (Chunk c : host.chunks) {
            long cStart = start;
            long cEnd = start + c.length;
            start = cEnd;
            if (cEnd <= pos || cStart >= end) {
                out.add(c);
                continue;
            }
            if (cStart < pos) out.add(sliceChunk(host, c, 0, pos - cStart));
            if (cEnd > end) out.add(sliceChunk(host, c, end - cStart, c.length - (end - cStart)));
        }
        host.chunks.clear();
        host.chunks.addAll(out);
        rebuildIndex(host);
    }

    static void applyInsertChunks(HexEditorActivity host, long pos, byte[] data) {
        if (data.length == 0) return;
        if (pos >= host.size || host.chunks.isEmpty()) {
            host.chunks.add(new Chunk(data.clone()));
            rebuildIndex(host);
            return;
        }
        splitAt(host, pos);
        int idx = findChunkIndex(host, pos);
        if (idx >= host.chunks.size()) host.chunks.add(new Chunk(data.clone()));
        else host.chunks.add(idx, new Chunk(data.clone()));
        rebuildIndex(host);
    }

    /**
     * Replaces {@code oldLen} virtual bytes at {@code pos} with {@code data} (any
     * length, including empty for a deletion). Length-preserving edits on the
     * un-structural path stay in the fast {@link HexEditorActivity#mods} map; anything else bakes
     * the state into chunks once and splices there.
     */
    static void splice(HexEditorActivity host, long pos, long oldLen, byte[] data) {
        if (oldLen < 0) oldLen = 0;
        pos = Math.max(0, Math.min(pos, host.size));
        long end = Math.min(pos + oldLen, host.size);
        oldLen = end - pos;
        if (!host.structural) {
            if (data.length == oldLen && oldLen > 0 && data.length <= 64 * 1024) {
                for (int i = 0; i < data.length; i++) {
                    int value = data[i] & 0xFF;
                    try {
                        if (host.pageCache.read(pos + i) == value) host.mods.remove(pos + i);
                        else host.mods.put(pos + i, value);
                    } catch (IOException error) { host.mods.put(pos + i, value); }
                }
                return;
            }
            bakeStructural(host);
        }
        // Chunk fast path: same-length write fully inside one memory chunk.
        if (data.length == oldLen && oldLen > 0 && !host.chunks.isEmpty()) {
            int idx = findChunkIndex(host, pos);
            if (idx < host.chunks.size()) {
                Chunk c = host.chunks.get(idx);
                long off = pos - host.chunkStarts[idx];
                if (c.memory && off + oldLen <= c.length) {
                    System.arraycopy(data, 0, c.data, c.dataOffset + (int) off, data.length);
                    return;
                }
            }
        }
        if (oldLen > 0) applyDeleteChunks(host, pos, pos + oldLen);
        applyInsertChunks(host, pos, data);
    }

    /** Moves all fast-path edits into the chunk model; from here on everything splices. */
    static void bakeStructural(HexEditorActivity host) {
        if (host.structural) return;
        host.structural = true;
        host.chunks.clear();
        long position = 0;
        ByteArrayOutputStream run = new ByteArrayOutputStream();
        for (Map.Entry<Long, Integer> e : host.mods.entrySet()) {
            if (e.getKey() != position) {
                if (run.size() > 0) { host.chunks.add(new Chunk(run.toByteArray())); run.reset(); }
                if (e.getKey() > position) host.chunks.add(new Chunk(position, e.getKey() - position));
            }
            run.write(e.getValue());
            position = e.getKey() + 1;
        }
        if (run.size() > 0) host.chunks.add(new Chunk(run.toByteArray()));
        if (position < host.size) host.chunks.add(new Chunk(position, host.size - position));
        host.mods.clear();
        rebuildIndex(host);
    }

    static int readByte(HexEditorActivity host, long pos) {
        if (pos < 0 || pos >= host.size) return -1;
        if (!host.structural) {
            Integer modded = host.mods.get(pos);
            if (modded != null) return modded;
            try {
                return host.pageCache.read(pos);
            } catch (IOException e) {
                return -1;
            }
        }
        if (host.chunks.isEmpty()) return -1;
        int idx = findChunkIndex(host, pos);
        if (idx >= host.chunks.size()) return -1;
        Chunk c = host.chunks.get(idx);
        long off = pos - host.chunkStarts[idx];
        if (c.memory) return c.data[c.dataOffset + (int) off] & 0xFF;
        try {
            return host.pageCache.read(c.origOffset + off);
        } catch (IOException e) {
            return -1;
        }
    }

    /** Reads [start, end) efficiently: bulk reads per chunk, byte-wise only where needed. */
    public static byte[] readRange(HexEditorActivity host, long start, long end) {
        start = Math.max(0, start);
        end = Math.min(end, host.size);
        if (end <= start) return new byte[0];
        byte[] out = new byte[(int) (end - start)];
        int filled = 0;
        long vpos = start;
        while (vpos < end) {
            if (host.structural && host.chunks.isEmpty()) break;
            int idx = host.structural ? findChunkIndex(host, vpos) : -1;
            Chunk c = host.structural && idx < host.chunks.size() ? host.chunks.get(idx) : null;
            long take;
            if (c == null) {
                // Un-structural: a plain span of the original file + sparse in-place mods.
                take = end - vpos;
                try {
                    synchronized (host.raf) {
                        host.raf.seek(vpos);
                        int done = 0;
                        while (done < take) {
                            int r = host.raf.read(out, filled + done, (int) (take - done));
                            if (r <= 0) return Arrays.copyOf(out, filled + done);
                            done += r;
                        }
                    }
                } catch (IOException e) {
                    return Arrays.copyOf(out, filled);
                }
                for (Map.Entry<Long, Integer> e : host.mods.tailMap(vpos).entrySet()) {
                    if (e.getKey() >= vpos + take) break;
                    out[filled + (int) (e.getKey() - vpos)] = e.getValue().byteValue();
                }
            } else if (c.memory) {
                long inOff = vpos - host.chunkStarts[idx];
                take = Math.min(c.length - inOff, end - vpos);
                System.arraycopy(c.data, c.dataOffset + (int) inOff, out, filled, (int) take);
            } else {
                long inOff = vpos - host.chunkStarts[idx];
                take = Math.min(c.length - inOff, end - vpos);
                try {
                    synchronized (host.raf) {
                        host.raf.seek(c.origOffset + inOff);
                        int done = 0;
                        while (done < take) {
                            int r = host.raf.read(out, filled + done, (int) (take - done));
                            if (r <= 0) return Arrays.copyOf(out, filled + done);
                            done += r;
                        }
                    }
                } catch (IOException e) {
                    return Arrays.copyOf(out, filled);
                }
            }
            filled += (int) take;
            vpos += take;
        }
        return out;
    }

    static void inputNibble(HexEditorActivity host, int digit) {
        if (host.readOnly || host.busy || host.cursorPos >= host.size) return;
        int oldVal = readByte(host, host.cursorPos);
        if (oldVal == -1) return;
        boolean wasHigh = host.nibbleHigh;
        int newVal = wasHigh ? ((digit << 4) | (oldVal & 0x0F)) : ((oldVal & 0xF0) | digit);

        host.history.pushNibble(host.cursorPos, (byte) oldVal, (byte) newVal, wasHigh);
        synchronized (host) {
            splice(host, host.cursorPos, 1, new byte[]{(byte) newVal});
        }
        if (host.searchController != null) host.searchController.onDocumentChanged();
        host.nibbleHigh = !host.nibbleHigh;
        HexEditorSelectionOps.refreshRows(host, host.cursorPos, host.cursorPos);
        // Advance to the next byte only after the low (2nd) character was entered so both characters of the current byte can be edited
        if (!wasHigh && host.cursorPos + 1 < host.size) HexEditorSelectionOps.setCursor(host, host.cursorPos + 1, false);
        HexEditorSelectionOps.updateStatus(host);
    }
}
