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
import com.reandroid.arsc.io.BlockReader;
import com.reandroid.arsc.item.IntegerReference;
import com.reandroid.arsc.item.OffsetItem;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Iterator;

public class OffsetReferenceList<T extends OffsetItem> extends BlockList<T> implements DirectStreamReader {

    // Each configuration has its own offset array. Framework tables have thousands of small arrays.
    private static final int COMPACT_THRESHOLD = 128;

    private final IntegerReference countReference;
    private int[] mCompact;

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
        if (creator == getCreator()) return;
        int size = size();
        int[] offsets = mCompact;
        if (offsets == null) {
            offsets = new int[size];
            for (int i = 0; i < size; i++) {
                offsets[i] = super.get(i).getOffset();
            }
        }
        clearChildes();
        super.setCreator(creator);
        if (size == 0) return;
        if (creator == OffsetItem.CREATOR_OFFSET32 && size >= COMPACT_THRESHOLD) {
            mCompact = offsets;
        } else {
            super.setSize(size, false, true, null);
            for (int i = 0; i < size; i++) {
                super.get(i).setOffset(offsets[i]);
            }
        }
    }

    int compactOffset(int index) {
        return mCompact[index];
    }

    int[] compactArray() {
        return mCompact;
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
    public void setSize(int size, boolean notify, boolean createElements, T placeholder) {
        if (mCompact != null || (size >= COMPACT_THRESHOLD && getCreator() == OffsetItem.CREATOR_OFFSET32)) {
            if (mCompact == null) {
                int[] offsets = new int[size];
                int previous = super.size();
                for (int i = 0; i < previous; i++) {
                    offsets[i] = super.get(i).getOffset();
                }
                Arrays.fill(offsets, previous, size, OffsetItem.NO_ENTRY);
                super.clearChildes();
                mCompact = offsets;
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
            return i < 0 || i >= size() ? null : (T) new CompactOffsetItem(this, i);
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
            if (counter.FOUND) return;
            counter.setCurrent(this);
            if (counter.END == this) {
                counter.FOUND = true;
                return;
            }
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
        int width = getCreator() == OffsetItem.CREATOR_OFFSET16 ? 2 : 4;
        if (size < 0 || size > reader.available() / width) {
            throw new IOException("Invalid offset count: " + size);
        }
        setSize(size);
        if (mCompact != null) {
            byte[] bytes = reader.getBuffer();
            int start = reader.getActualPosition();
            for (int i = 0; i < size; i++) {
                mCompact[i] = getLeInt(bytes, start + i * 4);
            }
            reader.offset(size * 4);
            return;
        }
        for (int i = 0; i < size; i++) {
            get(i).readBytes(reader);
        }
    }

    @Override
    public int readBytes(InputStream inputStream) throws IOException {
        int size = getCountReference().get();
        int width = getCreator() == OffsetItem.CREATOR_OFFSET16 ? 2 : 4;
        if (size < 0 || size > Integer.MAX_VALUE / width) {
            throw new IOException("Invalid offset count: " + size);
        }
        int length = size * width;
        try (BlockReader reader = new BlockReader(inputStream, length)) {
            onReadBytes(reader);
        }
        return length;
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
