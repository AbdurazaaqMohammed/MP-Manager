package com.reandroid.dex;

import com.reandroid.dex.data.CodeItem;
import com.reandroid.dex.data.InstructionList;
import com.reandroid.dex.ins.Ins;
import com.reandroid.dex.ins.InsGoto;
import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.smali.fix.SmaliGotoFix;
import com.reandroid.dex.smali.model.SmaliCodeSet;
import com.reandroid.dex.smali.model.SmaliInstruction;
import com.reandroid.dex.smali.model.SmaliLabelDestination;
import com.reandroid.dex.smali.model.SmaliMethod;
import java.util.Iterator;
import org.junit.Test;
import static org.junit.Assert.*;

public class BranchAddressTest {
    @Test public void appendReplacesTheCachedEndAddress() {
        InstructionList list = new CodeItem().getInstructionList();
        list.add(Opcode.NOP.newInstance());
        Ins end = list.getAtAddress(1);
        Ins target = Opcode.RETURN_VOID.newInstance();
        list.add(target);
        assertSame(target, list.getAtAddress(1));
        assertEquals(1, target.getAddress());
        assertSame(end, list.getAtAddress(2));
        assertEquals(2, end.getAddress());
    }

    @Test public void insertionAndRemovalKeepTheBranchTarget() {
        InstructionList list = new CodeItem().getInstructionList();
        InsGoto jump = Opcode.GOTO.newInstance();
        Ins target = Opcode.RETURN_VOID.newInstance();
        list.add(jump);
        list.add(target);
        jump.setData(1);
        assertSame(target, list.getAtAddress(1));
        Ins padding = Opcode.NOP.newInstance();
        list.add(false, 1, padding);
        assertEquals(2, jump.getData());
        assertSame(target, list.getAtAddress(jump.getTargetAddress()));
        assertTrue(list.remove(padding));
        assertEquals(1, jump.getData());
        assertSame(target, list.getAtAddress(jump.getTargetAddress()));
    }

    @Test public void wideningOneBranchAlsoWidensAnEarlierBranchAtTheLimit() {
        SmaliMethod method = new SmaliMethod();
        SmaliCodeSet code = method.getCodeSet();
        code.newInstruction(Opcode.GOTO).getAsSourceLabel().setLabelName(":near");
        code.newInstruction(Opcode.GOTO).getAsSourceLabel().setLabelName(":far");
        for (int i = 0; i < 125; i++) code.newInstruction(Opcode.NOP);
        label(code, ":near");
        code.newInstruction(Opcode.NOP);
        code.newInstruction(Opcode.NOP);
        label(code, ":far");
        code.newInstruction(Opcode.RETURN_VOID);
        code.updateAddresses();
        assertTrue(SmaliGotoFix.INSTANCE.apply(method));
        Iterator<SmaliInstruction> instructions = method.getInstructions();
        SmaliInstruction first = instructions.next();
        SmaliInstruction second = instructions.next();
        assertSame(Opcode.GOTO_16, first.getOpcode());
        assertSame(Opcode.GOTO_16, second.getOpcode());
        assertEquals(129, first.getDataAsLong());
        assertEquals(129, second.getDataAsLong());
        assertFalse(SmaliGotoFix.INSTANCE.apply(method));
    }

    private static void label(SmaliCodeSet code, String name) {
        SmaliLabelDestination label = new SmaliLabelDestination();
        label.setLabelName(name);
        code.add(label);
    }
}
