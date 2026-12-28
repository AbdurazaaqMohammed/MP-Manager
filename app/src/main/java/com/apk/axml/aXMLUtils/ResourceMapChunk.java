package com.apk.axml.aXMLUtils;

import java.io.IOException;
import java.util.LinkedList;
import java.util.List;

public class ResourceMapChunk extends Chunk<ResourceMapChunk.H> {

    public class H extends Chunk.Header{

        public H() {
            super(ChunkType.XmlResourceMap);
        }

        @Override
        public void writeEx(IntWriter w) throws IOException {

        }
    }

    public ResourceMapChunk(Chunk parent) {
        super(parent);
    }

    private LinkedList<Integer> ids;

    @Override
    public void preWrite() {
        List<StringPoolChunk.RawString> rss = stringPool().rawStrings;
        int[] idsByString = new int[rss.size()];
        for (int i = 0; i < rss.size(); i++) {
            idsByString[i] = rss.get(i).origin.id;
        }
        ids = new LinkedList<>();
        for (int id : ResourceIdMapLayout.build(idsByString)) ids.add(id);
        header.size = ids.size()*4+header.headerSize;
    }

    @Override
    public void writeEx(IntWriter w) throws IOException {
        for (int i:ids) w.write(i);
    }

}
