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
import com.reandroid.utils.ObjectsUtil;
import com.reandroid.utils.collection.ComputeIterator;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Iterator;

final class CompactInsTryItem extends InsTryItem {

    private final InsTryItem tryItem;

    CompactInsTryItem(InsTryItem tryItem) {
        super();
        this.tryItem = tryItem;
    }

    @Override
    public boolean isCompact() {
        return true;
    }
    @Override
    InsTryBlock getTryBlock() {
        return tryItem.getTryBlock();
    }

    @Override
    InsTryItem newCompact() {
        return tryItem.newCompact();
    }

    @Override
    public boolean compactWith(InsTryItem similar) {
        return false;
    }
    @Override
    public boolean flatten() {
        InsTryBlock tryBlock = getTryBlock();
        if (tryBlock != null) {
            InsTryItem self = this;
            int index = self.getIndex();
            InsTryItem replace = tryBlock.createNext();
            replace.merge(self);
            tryBlock.remove(self);
            tryBlock.moveTo(replace, index);
            replace.refresh();
            return true;
        }
        return false;
    }
    @Override
    HandlerOffsetArray getHandlerOffsetArray() {
        return tryItem.getHandlerOffsetArray();
    }
    @Override
    Iterator<InsCatchTypedHandler> getCatchTypedHandlers() {
        Iterator<InsCatchTypedHandler> iterator = getCatchTypedHandlerBlockList()
                .iterator();
        final InsTryItem parent = this;
        return ComputeIterator.of(iterator, handler -> handler.newCompact(parent));
    }
    @Override
    public InsCatchTypedHandler getCatchTypedHandler(int i) {
        return super.getCatchTypedHandler(i).newCompact(this);
    }

    @Override
    BlockList<InsCatchTypedHandler> getCatchTypedHandlerBlockList() {
        return tryItem.getCatchTypedHandlerBlockList();
    }
    @Override
    InsTryItem getTryItem() {
        return tryItem.getTryItem();
    }
    @Override
    public InsCatchAllHandler getCatchAllHandler() {
        InsCatchAllHandler catchAllHandler = tryItem.getCatchAllHandler();
        if (catchAllHandler != null) {
            catchAllHandler = catchAllHandler.newCompact(this);
        }
        return catchAllHandler;
    }

    @Override
    public InsCatchAllHandler getOrCreateCatchAll() {
        tryItem.getOrCreateCatchAll();
        return getCatchAllHandler();
    }

    @Override
    public int countBytes() {
        return 0;
    }
    @Override
    public int onWriteBytes(OutputStream stream) throws IOException {
        return 0;
    }
    @Override
    public byte[] getBytes() {
        return null;
    }
    @Override
    protected void onPreRefresh() {
    }
    @Override
    protected void onRefreshed() {
    }
    @Override
    public void onReadBytes(BlockReader reader) throws IOException {
    }
    @Override
    void updateCount() {
    }
    @Override
    void mergeHandlers(InsTryItem tryItem) {
    }
    @Override
    void mergeHandler(InsExceptionHandler handler) {
    }

    @Override
    public int hashCode() {
        return ObjectsUtil.hash(getClass(), super.hashCode());
    }

    @Override
    public String toString() {
        if (getParent() == null) {
            return "NULL";
        }
        return super.toString();
    }
}
