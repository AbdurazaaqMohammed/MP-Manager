/*
 *  Copyright (C) 2022 github.com/REAndroid
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.reandroid.dex.ins;

import com.reandroid.arsc.container.BlockList;
import com.reandroid.arsc.io.BlockReader;
import com.reandroid.arsc.item.AlignItem;
import com.reandroid.arsc.item.IntegerReference;
import com.reandroid.dex.data.CodeItem;
import com.reandroid.dex.data.DebugInfo;
import com.reandroid.dex.data.InstructionList;
import com.reandroid.dex.data.MethodDef;
import com.reandroid.dex.debug.DebugAdvance;
import com.reandroid.dex.debug.DebugElementBlock;
import com.reandroid.dex.debug.DebugSequence;
import com.reandroid.dex.program.InstructionLabel;
import com.reandroid.dex.program.InstructionLabelSet;
import com.reandroid.dex.smali.model.SmaliCodeSet;
import com.reandroid.dex.smali.model.SmaliInstruction;
import com.reandroid.utils.NumbersUtil;
import com.reandroid.utils.ObjectsUtil;
import com.reandroid.utils.collection.CombiningIterator;
import com.reandroid.utils.collection.EmptyIterator;
import com.reandroid.utils.collection.IterableIterator;
import com.reandroid.utils.collection.SingleIterator;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Iterator;

public class InsBlockList extends BlockList<Ins> {

    private final AlignItem blockAlign;
    private final IntegerReference codeUnitsReference;
    private final IntegerReference outSizReference;
    private final Iterable<? extends InstructionLabel> externalLabels;

    private NullInstruction mNullInstruction;

    private Ins[] mAddressMap;
    private IdentityHashMap<Ins, Integer> mInstructionAddresses;

    private boolean mLinked;
    private boolean mLocked;
    private boolean mSecondUpdateRequired;

    private Object mLockedBy;

    public InsBlockList(AlignItem blockAlign,
                        IntegerReference codeUnitsReference,
                        IntegerReference outSizReference,
                        Iterable<? extends InstructionLabel> externalLabels) {

        this.blockAlign = blockAlign;
        this.codeUnitsReference = codeUnitsReference;
        this.outSizReference = outSizReference;
        this.externalLabels = externalLabels;
    }

    public Ins getPrevious(Ins ins) {
        return get(indexOf(ins) - 1);
    }
    public Ins getNext(Ins ins) {
        int index = indexOf(ins);
        if (index >= 0) {
            return get(index + 1);
        }
        return null;
    }
    public Ins getAtAddress(int address) {
        Ins[] map = getAddressMap();
        if (address == map.length) {
            return getOrCreateNullInstruction();
        }
        if (address < 0 || address > map.length) {
            return null;
        }
        return map[address];
    }
    public int addressOf(Ins instruction) {
        Ins[] map = getAddressMap();
        Integer address = mInstructionAddresses.get(instruction);
        if (address != null) {
            return address;
        }
        if (instruction == getNullInstruction()) {
            return map.length;
        }
        return -1;
    }
    private Ins[] getAddressMap() {
        Ins[] map = this.mAddressMap;
        if (map != null) {
            return map;
        }
        map = buildAddressMap();
        IdentityHashMap<Ins, Integer> addresses = new IdentityHashMap<>();
        for (int i = 0; i < map.length; i++) {
            Ins ins = map[i];
            if (ins != null) {
                addresses.put(ins, i);
            }
        }
        this.mInstructionAddresses = addresses;
        this.mAddressMap = map;
        return map;
    }
    private void clearAddressMap() {
        this.mAddressMap = null;
        this.mInstructionAddresses = null;
    }
    private Ins[] buildAddressMap() {
        int size = size();
        int address = 0;
        int length = getCodeUnits();
        if (length < size) {
            length = size;
        }
        Ins[] map = new Ins[length];
        for(int i = 0; i < size; i++) {
            Ins ins = get(i);
            if (address >= length) {
                Ins[] update = new Ins[address + (size - i) * 3];
                System.arraycopy(map, 0, update, 0, length);
                map = update;
                length = map.length;
            }
            map[address] = ins;
            address += ins.getCodeUnits();
        }
        return address == length ? map : java.util.Arrays.copyOf(map, address);
    }
    public Iterator<InstructionLabel> getLabels() {
        return new IterableIterator<>(iterator()) {
            @Override
            public Iterator<InstructionLabel> iterator(Ins element) {
                Iterator<InstructionLabel> iterator = null;
                if (element instanceof InstructionLabelSet) {
                    iterator = ObjectsUtil.cast(((InstructionLabelSet) element).getLabels());
                }
                if (element instanceof InstructionLabel label) {
                    if (iterator == null) {
                        iterator = SingleIterator.of(label);
                    } else {
                        iterator = CombiningIterator.singleOne(label, iterator);
                    }
                }
                if (iterator == null) {
                    iterator = EmptyIterator.of();
                }
                return iterator;
            }
        };
    }

    public void onEditingInternal(InsBlockList insBlockList) {
        if (this.isLinked() && !insBlockList.isLinked()) {
            insBlockList.linkLocked();
            insBlockList.mLocked = false;
            insBlockList.mLockedBy = null;
        }
    }
    public boolean isLinked() {
        return mLinked;
    }
    public boolean isLocked() {
        return mLocked || mLockedBy != null;
    }
    public Object linkLocked() {
        return link(new Object());
    }
    public Object link(Object obj) {
        if (isLocked()) {
            return null;
        }
        if (mLinked) {
            if (obj == null) {
                return null;
            }
            unlink();
        }
        clearAddressMap();
        mLockedBy = obj;
        mLocked = true;
        linkTargetIns();
        linkExtraLines();
        mLinked = size() != 0;
        mLocked = false;
        return obj;
    }
    public void link() {
        if (mLinked || isLocked()) {
            return;
        }
        clearAddressMap();
        mLocked = true;
        linkTargetIns();
        linkExtraLines();
        mLinked = true;
        mLocked = false;
    }
    private void linkTargetIns() {
        mSecondUpdateRequired = false;
        int count = size();
        for(int i = 0; i < count; i++) {
            get(i).linkTargetInstruction();
        }
    }
    private void linkExtraLines() {
        linkExtraLinesDirect();
    }
    private void linkExtraLinesDirect() {
        InstructionList instructionList = getParentInstance(InstructionList.class);
        if (instructionList == null) {
            linkExtraLinesLegacy();
            return;
        }
        CodeItem codeItem = instructionList.getCodeItem();
        InsTryBlock tryBlock = codeItem.getTryBlock();
        DebugInfo debugInfo = codeItem.getDebugInfo();
        if (tryBlock == null && debugInfo == null) {
            return;
        }
        Ins[] map = getAddressMap();
        int length = map.length;
        if (tryBlock != null) {
            Iterator<InstructionLabel> iterator = tryBlock.getLabels();
            while (iterator.hasNext()) {
                linkExtraLine(iterator.next(), map, length);
            }
        }
        if (debugInfo != null) {
            DebugSequence sequence = debugInfo.getDebugSequence();
            if (sequence != null) {
                sequence.beginRemovedCache();
                try {
                    int count = sequence.size();
                    for (int i = 0; i < count; i++) {
                        DebugElementBlock element = sequence.get(i);
                        if (element instanceof DebugAdvance) {
                            continue;
                        }
                        linkExtraLine(element, map, length);
                    }
                } finally {
                    sequence.endRemovedCache();
                }
            }
        }
    }
    private void linkExtraLinesLegacy() {
        Iterator<? extends InstructionLabel> iterator = externalLabels.iterator();
        if (!iterator.hasNext()) {
            return;
        }
        Ins[] map = getAddressMap();
        int length = map.length;
        DebugSequence cachedSequence = null;
        try {
            while (iterator.hasNext()) {
                InstructionLabel label = iterator.next();
                if (cachedSequence == null && label instanceof DebugElementBlock) {
                    cachedSequence = ((DebugElementBlock) label).getParent(DebugSequence.class);
                    if (cachedSequence != null) {
                        cachedSequence.beginRemovedCache();
                    }
                }
                linkExtraLine(label, map, length);
            }
        } finally {
            if (cachedSequence != null) {
                cachedSequence.endRemovedCache();
            }
        }
    }
    private void linkExtraLine(InstructionLabel label, Ins[] map, int length) {
        if (label.isRemoved() ||
                label.getTargetInstruction() != null) {
            return;
        }
        int address = label.getTargetAddress();
        if (label instanceof DebugElementBlock) {
            if (address < 0 || address >= length || map[address] == null) {
                return;
            }
        }
        Ins target;
        if (address == length) {
            target = getOrCreateNullInstruction();
        } else {
            target = map[address];
        }
        if (target == null) {
            throw new NullPointerException("Invalid address " + address + ": " + label);
        }
        label.setTargetInstruction(target);
    }

    public void unlinkLocked(Object obj) {
        unlink(obj, true);
    }
    public void unlink(Object obj) {
        unlink(obj, false);
    }
    public void unlink(Object obj, boolean update) {
        if (update) {
            // An append changes the end address without acquiring a link lock.
            clearAddressMap();
            mSecondUpdateRequired = true;
        }
        if (mLocked) {
            return;
        }
        if (obj == null || obj != mLockedBy) {
            return;
        }
        mLocked = true;
        if (!mLinked) {
            if (!update) {
                mLocked = false;
                mLockedBy = null;
                return;
            }
            linkTargetIns();
            linkExtraLines();
        }
        if (update || mSecondUpdateRequired) {
            update();
        }
        unlinkTargets();
        mLocked = false;
        mLockedBy = null;
    }
    public void unlink() {
        if (!mLinked || isLocked()) {
            mSecondUpdateRequired = true;
            return;
        }
        mLocked = true;
        update();
        unlinkTargets();
        updateCodeUnits();
        mLocked = false;
    }
    public void dropLink(Object lock) {
        if (lock == null || lock != mLockedBy) {
            return;
        }
        mLockedBy = null;
        mLinked = false;
        clearAddressMap();
    }

    private void unlinkTargets() {
        int size = size();
        for(int i = 0; i < size; i++) {
            get(i).detachTargetInstructions();
        }
        removeNullInstruction();
        unlinkExternalLabelsDirect();
        mLinked = false;
        clearAddressMap();
    }
    private void unlinkExternalLabelsDirect() {
        InstructionList instructionList = getParentInstance(InstructionList.class);
        if (instructionList == null) {
            for (InstructionLabel label : this.externalLabels) {
                clearTarget(label);
            }
            return;
        }
        CodeItem codeItem = instructionList.getCodeItem();
        InsTryBlock tryBlock = codeItem.getTryBlock();
        if (tryBlock != null) {
            Iterator<InstructionLabel> iterator = tryBlock.getLabels();
            while (iterator.hasNext()) {
                clearTarget(iterator.next());
            }
        }
        DebugInfo debugInfo = codeItem.getDebugInfo();
        if (debugInfo != null) {
            DebugSequence sequence = debugInfo.getDebugSequence();
            if (sequence != null) {
                int count = sequence.size();
                for (int i = 0; i < count; i++) {
                    DebugElementBlock element = sequence.get(i);
                    if (element instanceof DebugAdvance) {
                        continue;
                    }
                    clearTarget(element);
                }
            }
        }
    }
    private static void clearTarget(InstructionLabel label) {
        if (label.getTargetInstruction() != null) {
            label.setTargetInstruction(null);
        }
    }
    private void update() {
        do {
            mSecondUpdateRequired = false;
            updateInsTarget();
            updateExtraLines();
        } while (mSecondUpdateRequired);
    }
    private void updateInsTarget() {
        clearAddressMap();
        int size = size();
        for(int i = 0; i < size; i++) {
            get(i).updateTargetAddress();
        }
    }
    private void updateExtraLines() {
        for (InstructionLabel label : externalLabels) {
            label.updateTarget();
        }
    }
    private String getCurrentMethodForDebug() {
        InstructionList instructionList = getParentInstance(InstructionList.class);
        if (instructionList != null) {
            MethodDef methodDef = instructionList.getCodeItem().getMethodDef();
            if (methodDef != null) {
                return methodDef.getKey().toString();
            }
        }
        return null;
    }
    public NullInstruction getNullInstruction() {
        NullInstruction nullInstruction = this.mNullInstruction;
        if (nullInstruction != null) {
            nullInstruction.setParent(this);
            nullInstruction.setIndex(getCount());
        }
        return nullInstruction;
    }
    public NullInstruction getOrCreateNullInstruction() {
        NullInstruction nullInstruction = this.mNullInstruction;
        if (nullInstruction == null) {
            nullInstruction = new NullInstruction();
            this.mNullInstruction = nullInstruction;
        }
        nullInstruction.setParent(this);
        nullInstruction.setIndex(getCount());
        return nullInstruction;
    }
    public void removeNullInstruction() {
        NullInstruction nullInstruction = this.mNullInstruction;
        if (nullInstruction != null) {
            this.mNullInstruction = null;
            nullInstruction.setParent(null);
            nullInstruction.setIndex(-1);
        }
    }
    public int getCodeUnits() {
        return codeUnitsReference.get();
    }
    public int getOutSize() {
        return outSizReference.get();
    }
    public void updateCodeUnits() {
        updateCodeUnits(false);
    }
    public void updateCodeUnits(boolean refresh) {
        int address = 0;
        int outSize = 0;
        int count = size();
        Ins payloadIns = null;
        for(int i = 0; i < count; i++) {
            Ins ins = get(i);
            if (refresh) {
                ins.refresh();
            }
            if (payloadIns == null && ins instanceof PayloadData) {
                if ((address % 2) != 0) {
                    payloadIns = ins;
                }
            }
            address += ins.getCodeUnits();
            outSize = NumbersUtil.max(ins.getOutSize(), outSize);
        }
        codeUnitsReference.set(address);
        outSizReference.set(outSize);
        blockAlign.align(address * 2);
        alignPayload(payloadIns);
    }
    private void alignPayload(Ins payloadIns) {
        if (payloadIns == null) {
            return;
        }
        InstructionList instructionList = getParentInstance(InstructionList.class);
        Ins previous = get(payloadIns.getIndex() - 1);
        if (previous != null && previous.is(Opcode.NOP)) {
            instructionList.remove(previous);
        } else {
            instructionList.createAt(false, payloadIns.getIndex(), Opcode.NOP);
        }
        updateCodeUnits();
    }

    @Override
    protected void refreshChildes() {
        updateCodeUnits(true);
    }

    protected void onRefreshed() {
        super.onRefreshed();
        mLocked = false;
        mSecondUpdateRequired = false;
        unlink();
        mLockedBy = null;
    }
    @Override
    public void onReadBytes(BlockReader reader) throws IOException {
        mLockedBy = new Object();
        int insCodeUnits = codeUnitsReference.get();
        int position = reader.getPosition() + insCodeUnits * 2;
        int zeroPosition = reader.getPosition();

        int count = (insCodeUnits + 1) / 2;
        ensureCapacity(count);

        while (reader.getPosition() < position) {
            Opcode<?> opcode = Opcode.read(reader);
            Ins ins = opcode.newInstance();
            add(ins);
            ins.readBytes(reader);
        }
        trimToSize();
        if (position != reader.getPosition()) {
            // should not reach here
            reader.seek(position);
        }
        int totalRead = reader.getPosition() - zeroPosition;
        blockAlign.align(totalRead);
        reader.offset(blockAlign.size());
        mLocked = false;
        mLinked = false;
        mLockedBy = null;
    }
    public void merge(InsBlockList insBlockList) {
        if (insBlockList == this) {
            return;
        }
        mLockedBy = new Object();
        mLocked = true;
        clearChildes();
        int address = 0;
        int outSize = 0;
        int size = insBlockList.size();
        ensureCapacity(size);
        for(int i = 0; i < size; i++) {
            Ins coming = insBlockList.get(i);
            Ins ins = coming.getOpcode().newInstance();
            add(ins);
            ins.merge(coming);
            address += ins.getCodeUnits();
            outSize = NumbersUtil.max(ins.getOutSize(), outSize);
        }
        mLocked = false;
        mLinked = false;
        mLockedBy = null;
        codeUnitsReference.set(address);
        outSizReference.set(outSize);
        blockAlign.align(address * 2);
    }

    public void fromSmali(SmaliCodeSet smaliCodeSet) {
        boolean empty = size() == 0;
        Object obj = linkLocked();
        ensureCapacity(smaliCodeSet.getInstructionsCount());
        int address = 0;
        int outSize = 0;
        Iterator<SmaliInstruction> iterator = smaliCodeSet.getInstructions();
        while (iterator.hasNext()) {
            SmaliInstruction smaliInstruction = iterator.next();
            Ins ins = smaliInstruction.getOpcode().newInstance();
            add(ins);
            ins.fromSmali(smaliInstruction);
            address += ins.getCodeUnits();
            outSize = NumbersUtil.max(ins.getOutSize(), outSize);
        }
        if (empty) {
            dropLink(obj);
        } else {
            unlinkLocked(obj);
        }
        codeUnitsReference.set(address);
        outSizReference.set(outSize);
        blockAlign.align(address * 2);
    }
    @Override
    public int hashCode() {
        int hash = 0;
        int size = size();
        if (size != 0) {
            hash = hash * 31 + get(0).hashCode();
            if (size > 2) {
                hash = hash * 31 + get(size / 2).hashCode();
            }
            if (size != 1) {
                Ins last = get(size - 1);
                hash = hash * 31 + last.hashCode();
            }
            hash = hash * 31 + size;
        }
        return hash;
    }
}
