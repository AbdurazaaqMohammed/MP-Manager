/*
 *  Copyright (C) 2022 github.com/REAndroid
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package com.reandroid.arsc.list;

import com.reandroid.arsc.base.BlockCounter;
import com.reandroid.arsc.base.Creator;
import com.reandroid.arsc.base.DirectStreamReader;
import com.reandroid.arsc.container.BlockList;
import com.reandroid.arsc.header.TypeHeader;
import com.reandroid.arsc.io.BlockReader;
import com.reandroid.arsc.item.IntegerReference;
import com.reandroid.arsc.item.OffsetItem;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Iterator;

public class OffsetReferenceList<T extends OffsetItem> extends BlockList<T> implements DirectStreamReader {

    /** Slot counts above this threshold use a compact int[] instead of one OffsetItem per slot. */
    private static final int COMPACT_THRESHOLD = 200000;

    private final IntegerReference countReference;
    private int[] mCompact;
    private int mCompactEncoding = TypeHeader.OFFSET_32;

    public OffsetReferenceList(IntegerReference countReference, Creator<? extends T> creator) {
        super(creator);
        this.countReference = countReference;
    }

    public IntegerReference getCountReference() {
        return countReference;
    }

    public void clear() {
        clearChildes();
    }

    @Override
    public void clearChildes() {
        mCompact = null;
        super.clearChildes();
    }

    @Override
    public void setCreator(Creator<? extends T> creator) {
        if (mCompact != null && creator != getCreator()) {
            materializeCompact();
        }
        super.setCreator(creator);
    }

    void setCompactEncoding(int encoding) {
        if (mCompact != null && encoding != TypeHeader.OFFSET_32) {
            materializeCompact();
        }
        mCompactEncoding = encoding;
    }

    boolean isCompact() {
        return mCompact != null;
    }

    int compactOffset(int index) {
        return mCompact[index];
    }

    int[] compactArray() {
        return mCompact;
    }

    /** Converts the compact array back to regular OffsetItem objects. */
    private void materializeCompact() {
        if (mCompact == null) {
            return;
        }
        int[] source = mCompact;
        mCompact = null;
        super.setSize(source.length);
        for (int i = 0; i < source.length; i++) {
            super.get(i).setOffset(source[i]);
        }
    }

    @Override
    public int size() {
        return mCompact != null ? mCompact.length : super.size();
    }

    @Override
    public void setSize(int size) {
        setSize(size, false, true, null);
    }

    @Override
    public void setSize(int size, boolean notify) {
        setSize(size, notify, true, null);
    }

    @Override
    public void setSize(int size, boolean notify, boolean createElements) {
        setSize(size, notify, createElements, null);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void setSize(int size, boolean notify, boolean createElements, T placeholder) {
        if (mCompact != null || (size >= COMPACT_THRESHOLD && mCompactEncoding == TypeHeader.OFFSET_32)) {
            if (mCompact == null) {
                mCompact = new int[size];
                Arrays.fill(mCompact, OffsetItem.NO_ENTRY);
                super.clearChildes();
            } else if (mCompact.length != size) {
                int oldLength = mCompact.length;
                mCompact = Arrays.copyOf(mCompact, size);
                if (size > oldLength) {
                    Arrays.fill(mCompact, oldLength, size, OffsetItem.NO_ENTRY);
                }
            }
            getCountReference().set(size);
        } else {
            super.setSize(size, notify, createElements, placeholder);
            getCountReference().set(size);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get(int i) {
        if (mCompact != null) {
            return (T) new CompactOffsetItem(this, i);
        }
        return super.get(i);
    }

    @Override
    public Iterator<T> iterator() {
        if (mCompact == null) {
            return super.iterator();
        }
        final int size = mCompact.length;
        return new Iterator<T>() {
            private int index;
            @Override
            public boolean hasNext() {
                return index < size;
            }
            @Override
            @SuppressWarnings("unchecked")
            public T next() {
                return (T) new CompactOffsetItem(OffsetReferenceList.this, index++);
            }
        };
    }

    @Override
    public int countBytes() {
        if (mCompact != null) {
            return mCompact.length * 4;
        }
        return super.countBytes();
    }

    @Override
    public byte[] getBytes() {
        if (mCompact != null) {
            byte[] bytes = new byte[mCompact.length * 4];
            for (int i = 0; i < mCompact.length; i++) {
                putLeInt(bytes, i * 4, mCompact[i]);
            }
            return bytes;
        }
        return super.getBytes();
    }

    @Override
    protected int onWriteBytes(OutputStream stream) throws IOException {
        if (mCompact != null) {
            byte[] bytes = getBytes();
            stream.write(bytes);
            return bytes.length;
        }
        return super.onWriteBytes(stream);
    }

    @Override
    public void onCountUpTo(BlockCounter counter) {
        if (mCompact != null) {
            counter.setCurrent(this);
            counter.addCount(countBytes());
            return;
        }
        super.onCountUpTo(counter);
    }

    @Override
    protected boolean hasSimilarEntries() {
        return true;
    }

    @Override
    protected void refreshChildes() {
    }

    @Override
    protected void onReadBytes(BlockReader reader) throws IOException {
        int size = getCountReference().get();
        setSize(size);
        if (mCompact != null) {
            byte[] bytes = new byte[size * 4];
            reader.readFully(bytes);
            for (int i = 0; i < size; i++) {
                mCompact[i] = getLeInt(bytes, i * 4);
            }
            return;
        }
        for (int i = 0; i < size; i++) {
            get(i).readBytes(reader);
        }
    }

    @Override
    public int readBytes(InputStream inputStream) throws IOException {
        int size = getCountReference().get();
        setSize(size);
        if (mCompact != null) {
            byte[] bytes = new byte[size * 4];
            int total = 0;
            while (total < bytes.length) {
                int read = inputStream.read(bytes, total, bytes.length - total);
                if (read < 0) {
                    break;
                }
                total += read;
            }
            for (int i = 0; i < size; i++) {
                mCompact[i] = getLeInt(bytes, i * 4);
            }
            return total;
        }
        int count = 0;
        for (int i = 0; i < size; i++) {
            count += get(i).readBytes(inputStream);
        }
        return count;
    }

    private static int getLeInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff)
                | ((bytes[offset + 1] & 0xff) << 8)
                | ((bytes[offset + 2] & 0xff) << 16)
                | ((bytes[offset + 3] & 0xff) << 24);
    }

    private static void putLeInt(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) value;
        bytes[offset + 1] = (byte) (value >>> 8);
        bytes[offset + 2] = (byte) (value >>> 16);
        bytes[offset + 3] = (byte) (value >>> 24);
    }

    /** Short-lived view over one slot of the compact int[] backend. */
    private static final class CompactOffsetItem extends OffsetItem {
        private final OffsetReferenceList<?> list;
        private int slot;

        CompactOffsetItem(OffsetReferenceList<?> list, int slot) {
            this.list = list;
            this.slot = slot;
            setIndex(slot);
            setParent(list);
        }

        @Override
        public int getOffset() {
            return list.compactOffset(slot);
        }

        @Override
        public void setOffset(int offset) {
            list.mCompact[slot] = offset;
        }

        @Override
        public int getIdx() {
            return slot;
        }

        @Override
        public void setIdx(int idx) {
            this.slot = idx;
            setIndex(idx);
        }

        @Override
        protected int itemBytesLength() {
            return 4;
        }

        @Override
        protected void parseOffset(byte[] bytes) {
            list.mCompact[slot] = getInteger(bytes, 0);
        }

        @Override
        protected void writeOffset(byte[] bytes) {
            putInteger(bytes, 0, getOffset());
        }
    }
}
