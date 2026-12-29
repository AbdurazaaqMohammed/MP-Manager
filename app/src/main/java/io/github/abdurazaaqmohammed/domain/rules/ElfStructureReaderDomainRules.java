package io.github.abdurazaaqmohammed.domain.rules;

import java.math.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;

public final class ElfStructureReaderDomainRules {
    public static final ElfStructureReaderDomainRules defaultInstance = new ElfStructureReaderDomainRules();

    private ElfStructureReaderDomainRules() {}

    public String dynamicTagName(long tag) {
        switch ((int) tag) {
            case 0: return "DT_NULL";
            case 1: return "DT_NEEDED";
            case 2: return "DT_PLTRELSZ";
            case 3: return "DT_PLTGOT";
            case 4: return "DT_HASH";
            case 5: return "DT_STRTAB";
            case 6: return "DT_SYMTAB";
            case 7: return "DT_RELA";
            case 8: return "DT_RELASZ";
            case 9: return "DT_RELAENT";
            case 10: return "DT_STRSZ";
            case 11: return "DT_SYMENT";
            case 12: return "DT_INIT";
            case 13: return "DT_FINI";
            case 14: return "DT_SONAME";
            case 15: return "DT_RPATH";
            case 16: return "DT_SYMBOLIC";
            case 17: return "DT_REL";
            case 18: return "DT_RELSZ";
            case 19: return "DT_RELENT";
            case 20: return "DT_PLTREL";
            case 21: return "DT_DEBUG";
            case 22: return "DT_TEXTREL";
            case 23: return "DT_JMPREL";
            case 24: return "DT_BIND_NOW";
            case 25: return "DT_INIT_ARRAY";
            case 26: return "DT_FINI_ARRAY";
            case 27: return "DT_INIT_ARRAYSZ";
            case 28: return "DT_FINI_ARRAYSZ";
            case 29: return "DT_RUNPATH";
            case 30: return "DT_FLAGS";
            case 32: return "DT_PREINIT_ARRAY";
            case 33: return "DT_PREINIT_ARRAYSZ";
            case 0x6ffffef5: return "DT_GNU_HASH";
            case 0x6ffffff0: return "DT_VERSYM";
            case 0x6ffffff9: return "DT_RELACOUNT";
            case 0x6ffffffa: return "DT_RELCOUNT";
            case 0x6ffffffb: return "DT_FLAGS_1";
            case 0x6ffffffe: return "DT_VERNEED";
            case 0x6fffffff: return "DT_VERNEEDNUM";
            case 0x7ffffffd: return "DT_AUXILIARY";
            case 0x7fffffff: return "DT_FILTER";
            default: return "DT_0x" + Long.toHexString(tag);
        }
    }

    public String noteTypeName(String owner, int type) {
        if ("GNU".equals(owner)) {
            switch (type) {
                case 1: return "NT_GNU_ABI_TAG";
                case 3: return "NT_GNU_BUILD_ID";
                case 4: return "NT_GNU_GOLD_VERSION";
                case 5: return "NT_GNU_PROPERTY_TYPE_0";
                default: return "NT_GNU_" + type;
            }
        }
        if ("Android".equals(owner)) {
            if (type == 1) return "NT_ANDROID_TYPE_IDENT";
            return "NT_ANDROID_" + type;
        }
        return "NOTE_" + type + (owner.isEmpty() ? "" : " (" + owner + ")");
    }

    public int encodedSize(int enc) {
        switch (enc & 0x0F) {
            case 0x00: return 8; // absptr, assume 64-bit target; adjusted below typically unused
            case 0x01: return -1; // uleb128 variable
            case 0x02: return 2;
            case 0x03: return 4;
            case 0x04: return 8;
            case 0x09: return -1;
            case 0x0A: return 2;
            case 0x0B: return 4;
            case 0x0C: return 8;
            default: return -1;
        }
    }

    public String typeName(int t) {
        switch (t) {
            case 1: return "REL";
            case 2: return "EXEC";
            case 3: return "DYN";
            case 4: return "CORE";
            default: return "0x" + Integer.toHexString(t);
        }
    }
}