package io.github.abdu.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.util.io.StorageUtil;

public class StorageUtilVolumeTest {

    @Test
    public void appSpecificExternalDirMapsBackToVolumeRoot() {
        assertEquals("/storage/ABCD-1234", StorageUtil.volumeRootFromAppSpecificDir(
                "/storage/ABCD-1234/Android/data/io.example.app/files"));
        assertEquals("/storage/emulated/0", StorageUtil.volumeRootFromAppSpecificDir(
                "/storage/emulated/0/Android/data/io.example.app/files/Movies"));
        assertNull(StorageUtil.volumeRootFromAppSpecificDir("/data/user/0/io.example.app/files"));
        assertNull(StorageUtil.volumeRootFromAppSpecificDir("/Android/data/io.example.app/files"));
        assertNull(StorageUtil.volumeRootFromAppSpecificDir(null));
    }

    @Test
    public void storageRootUuidSkipsPseudoRoots() {
        assertEquals("0000-0000", StorageUtil.uuidFromStorageRoot("/storage/0000-0000"));
        assertNull(StorageUtil.uuidFromStorageRoot("/storage/emulated"));
        assertNull(StorageUtil.uuidFromStorageRoot("/storage/self"));
        assertNull(StorageUtil.uuidFromStorageRoot("/mnt/media_rw/0000-0000"));
        assertNull(StorageUtil.uuidFromStorageRoot(null));
    }

    @Test
    public void treeDocumentIdsMatchOnlyTheirOwnVolume() {
        String uuid = "0000-0000";
        assertEquals("0000-0000:", StorageUtil.volumeRootDocId(uuid));
        assertTrue(StorageUtil.isTreeDocIdForVolume("0000-0000:", uuid));
        assertTrue(StorageUtil.isTreeDocIdForVolume("0000-0000", uuid));
        assertTrue(StorageUtil.isTreeDocIdForVolume("0000-0000:Documents", uuid));
        assertFalse(StorageUtil.isTreeDocIdForVolume("0000-0001:", uuid));
        assertFalse(StorageUtil.isTreeDocIdForVolume("primary:", uuid));
        assertFalse(StorageUtil.isTreeDocIdForVolume(null, uuid));
        assertFalse(StorageUtil.isTreeDocIdForVolume("0000-0000:", null));
    }
}
