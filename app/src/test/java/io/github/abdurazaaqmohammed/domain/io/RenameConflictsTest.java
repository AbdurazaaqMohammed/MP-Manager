package io.github.abdurazaaqmohammed.domain.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import io.github.abdu.domain.io.RenameConflicts;
import io.github.abdu.domain.io.RenamePlan;

public class RenameConflictsTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void collisionSuffix() throws IOException {
        File dir = tempFolder.getRoot();
        File b = new File(dir, "b.txt");
        File c = new File(dir, "c.txt");
        assertTrue(c.createNewFile());
        RenamePlan plan = new RenamePlan(b, "b.txt", "c.txt");
        RenameConflicts.resolve(Collections.singletonList(plan));
        assertEquals("c.txt (1)", plan.newName);
    }

    @Test
    public void invalidNameError() {
        RenamePlan plan = new RenamePlan(new File(tempFolder.getRoot(), "a.txt"), "a.txt", "x/y");
        RenameConflicts.resolve(Collections.singletonList(plan));
        assertEquals("Invalid file name", plan.error);
    }
}