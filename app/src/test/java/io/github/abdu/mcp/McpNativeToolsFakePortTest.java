package io.github.abdu.mcp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.abdu.domain.mcp.tools.McpNativeRePort;
import io.github.abdu.nativelib.ElfParser;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.github.abdu.mcp.McpJson;
import io.github.abdu.mcp.McpNativeTools;
import io.github.abdu.mcp.McpPathPolicy;
import io.github.abdu.mcp.McpToolContext;

/**
 * Fake-port workflow tests for {@link McpNativeTools}: a recording
 * {@link McpNativeRePort} fake verifies argument forwarding, defaults,
 * clamps, and exception mapping on the JVM without Android Context.
 */
public class McpNativeToolsFakePortTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private FakeNativeRePort fake;
    private McpPathPolicy policy;

    @Before
    public void setUp() {
        policy = new McpPathPolicy(folder.getRoot(), "[]");
        fake = new FakeNativeRePort();
    }

    private McpNativeTools tools(File fixture) {
        return new McpNativeTools(new McpToolContext(policy), () -> fake);
    }

    // Row 0: minimal ELF64 fixture (MCP3.md row 0).
    private File minimalElf64Fixture() throws IOException {
        byte[] data = new byte[1144];
        data[0] = 0x7F;
        data[1] = 'E';
        data[2] = 'L';
        data[3] = 'F';
        data[4] = 2;  // EI_CLASS = ELF64
        data[5] = 1;  // EI_DATA = little-endian
        data[6] = 1;  // EI_VERSION
        put16(data, 16, 3);        // e_type = ET_DYN
        put16(data, 18, 0xB7);     // e_machine = AArch64
        put32(data, 20, 1);        // e_version
        put64(data, 24, 0x400000L); // e_entry
        put64(data, 32, 64);       // e_phoff
        put64(data, 40, 0);        // e_shoff
        put16(data, 52, 64);       // e_ehsize
        put16(data, 54, 56);       // e_phentsize
        put16(data, 56, 1);        // e_phnum
        put16(data, 58, 64);       // e_shentsize
        put16(data, 60, 0);        // e_shnum
        put16(data, 62, 0);        // e_shstrndx
        put32(data, 64, 1);        // PT_LOAD
        put32(data, 68, 4);        // p_flags = PF_R
        put64(data, 72, 64);       // p_offset
        put64(data, 80, 0x400000L); // p_vaddr
        put64(data, 88, 0x400000L); // p_paddr
        put64(data, 96, 1040);     // p_filesz
        put64(data, 104, 1040);    // p_memsz
        put64(data, 112, 0x1000);  // p_align
        // Code bytes 120..1143 stay zero-filled.
        File file = folder.newFile("libfixture.so");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(data);
        }
        return file;
    }

    private static void put16(byte[] d, int off, int v) {
        d[off] = (byte) v;
        d[off + 1] = (byte) (v >>> 8);
    }

    private static void put32(byte[] d, int off, long v) {
        for (int i = 0; i < 4; i++) d[off + i] = (byte) (v >>> (8 * i));
    }

    private static void put64(byte[] d, int off, long v) {
        for (int i = 0; i < 8; i++) d[off + i] = (byte) (v >>> (8 * i));
    }

    private static JsonObject pathArgs(File fixture) {
        JsonObject args = new JsonObject();
        args.addProperty("path", fixture.getAbsolutePath());
        return args;
    }

    // Row 1: inspect forwards lib/elf/result by identity and keeps the mutation.
    @Test
    public void inspectForwardsLibFileElfAndMutatesResult() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject returned = tools(fixture).inspect(pathArgs(fixture));

        assertEquals(fixture.getAbsolutePath(), fake.inspectFile.getAbsolutePath());
        assertEquals(0xB7, fake.inspectElf.machine);
        assertTrue(fake.inspectElf.is64);
        assertSame(fake.inspectResult, returned);
        assertEquals("ELF64", returned.get("class").getAsString());
        assertEquals(0xB7, returned.get("machine_id").getAsInt());
        assertEquals(2, returned.get("dart_functions").getAsInt());
    }

    // Row 2: strings case forwards label/filter with default minLen/offset/max.
    @Test
    public void stringsCaseForwardsLabelFilterAndDefaults() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject payload = new JsonObject();
        payload.addProperty("marker", "payload");
        fake.payload = payload;

        JsonObject args = pathArgs(fixture);
        args.addProperty("kind", "strings");
        args.addProperty("filter", "_jvm");
        JsonObject returned = tools(fixture).listItems(args);

        assertSame(payload, returned);
        assertEquals(fixture.getName(), fake.stringsLabel);
        assertEquals("_jvm", fake.stringsFilter);
        assertEquals(0, fake.stringsMinLen);
        assertEquals(0, fake.stringsOffset);
        assertEquals(200, fake.stringsMax);
        assertFalse(returned.has("lib"));
        assertFalse(returned.has("kind"));
        assertFalse(returned.has("total"));
    }

    // Row 3: max_results clamps to 2000.
    @Test
    public void stringsClampsMaxTo2000() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject args = pathArgs(fixture);
        args.addProperty("kind", "strings");
        args.addProperty("max_results", 5000);
        tools(fixture).listItems(args);

        assertEquals(2000, fake.stringsMax);
    }

    // Row 4: symbols kind (explicit and default) never touches the port.
    @Test
    public void symbolsKindNeverTouchesPort() throws Exception {
        File fixture = minimalElf64Fixture();
        McpNativeTools tools = tools(fixture);

        JsonObject explicit = new JsonObject();
        explicit.addProperty("path", fixture.getAbsolutePath());
        explicit.addProperty("kind", "symbols");
        JsonObject r1 = tools.listItems(explicit);
        assertEquals("symbols", r1.get("kind").getAsString());
        assertEquals(0, r1.get("total").getAsInt());
        assertEquals(0, r1.get("returned").getAsInt());
        assertEquals(0, r1.getAsJsonArray("items").size());

        JsonObject defaulted = pathArgs(fixture);
        JsonObject r2 = tools.listItems(defaulted);
        assertEquals("symbols", r2.get("kind").getAsString());

        assertEquals(0, fake.calls);
    }

    // Row 5: listStrings IOException wraps into McpToolException.
    @Test
    public void listStringsIOExceptionWrapped() throws Exception {
        File fixture = minimalElf64Fixture();
        fake.stringsThrow = new IOException("disk");

        JsonObject args = pathArgs(fixture);
        args.addProperty("kind", "strings");
        try {
            tools(fixture).listItems(args);
            fail("expected McpToolException");
        } catch (McpJson.McpToolException e) {
            assertEquals("ELF read failed: disk", e.getMessage());
        }
    }

    // Row 6: disassemble forwards machine/code/start/thumb/count/byAddr.
    @Test
    public void forwardsMachineCodeStartThumbCountByAddr() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonArray list = new JsonArray();
        JsonObject i1 = new JsonObject();
        i1.addProperty("addr", "0x400000");
        list.add(i1);
        JsonObject i2 = new JsonObject();
        i2.addProperty("addr", "0x400004");
        list.add(i2);
        fake.disasmList = list;

        JsonObject args = pathArgs(fixture);
        args.addProperty("address", "0x400000");
        args.addProperty("count", 64);
        JsonObject returned = tools(fixture).disassemble(args);

        assertEquals(0xB7, fake.disasmMachine);
        assertEquals(1024, fake.disasmCode.length);
        assertEquals(0x400000L, fake.disasmStartAddr);
        assertFalse(fake.disasmThumb);
        assertEquals(64, fake.disasmCount);
        assertTrue(fake.disasmByAddr instanceof LinkedHashMap);
        assertTrue(fake.disasmByAddr.isEmpty());
        assertSame(list, returned.getAsJsonArray("instructions"));
        assertEquals(2, returned.get("decoded").getAsInt());
    }

    // Row 7: controlFlow forwards all params with an empty symbol list.
    @Test
    public void forwardsAllParamsWithEmptySymbolList() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject payload = new JsonObject();
        payload.addProperty("cfg", "x");
        fake.payload = payload;

        JsonObject args = pathArgs(fixture);
        args.addProperty("symbol", "_start");
        JsonObject returned = tools(fixture).controlFlow(args);

        assertEquals(fixture.getAbsolutePath(), fake.cfFile.getAbsolutePath());
        assertEquals(0xB7, fake.cfMachine);
        assertFalse(fake.cfThumb);
        assertEquals(fixture.getName(), fake.cfLabel);
        assertEquals("_start", fake.cfSymbol);
        assertEquals(null, fake.cfAddr);
        assertEquals(0L, fake.cfSizeHint);
        assertTrue(fake.cfAll.isEmpty());
        assertSame(payload, returned);
    }

    // Row 8: controlFlow IllegalArgumentException maps to McpToolException.
    @Test
    public void illegalArgumentBecomesToolException() throws Exception {
        File fixture = minimalElf64Fixture();
        fake.controlFlowThrow = new IllegalArgumentException("Bad target");

        JsonObject args = pathArgs(fixture);
        args.addProperty("symbol", "_start");
        try {
            tools(fixture).controlFlow(args);
            fail("expected McpToolException");
        } catch (McpJson.McpToolException e) {
            assertEquals("Bad target", e.getMessage());
        }
    }

    // Row 9: listFunctions forwards defaults and pagination.
    @Test
    public void forwardsDefaultsAndPagination() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject payload = new JsonObject();
        payload.addProperty("functions", "x");
        fake.payload = payload;

        JsonObject returned = tools(fixture).listFunctions(pathArgs(fixture));

        assertEquals("all", fake.listFunctionsFilter);
        assertEquals("", fake.listFunctionsQLower);
        assertEquals(0, fake.listFunctionsOffset);
        assertEquals(200, fake.listFunctionsMax);
        assertSame(payload, returned);
    }

    // Row 10: searchDart lowercases category and trims/lowercases the query.
    @Test
    public void forwardsCategoryAndLowercasedQuery() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject args = pathArgs(fixture);
        args.addProperty("category", "Strings");
        args.addProperty("query", "  Foo ");
        tools(fixture).searchDart(args);

        assertEquals("strings", fake.searchDartCategory);
        assertEquals("foo", fake.searchDartQLower);
        assertEquals(0, fake.searchDartOffset);
        assertEquals(200, fake.searchDartMax);
    }

    // Row 11: decompile forwards symbol/address/size override.
    @Test
    public void forwardsSymbolAddrAndSizeOverride() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject payload = new JsonObject();
        payload.addProperty("code", "x");
        fake.payload = payload;

        JsonObject args = pathArgs(fixture);
        args.addProperty("symbol", "foo");
        args.addProperty("size", 4096);
        JsonObject returned = tools(fixture).decompile(args);

        assertEquals(fixture.getAbsolutePath(), fake.decompileFile.getAbsolutePath());
        assertEquals(fixture.getName(), fake.decompileLabel);
        assertEquals("foo", fake.decompileSymbol);
        assertEquals(null, fake.decompileAddr);
        assertEquals(4096L, fake.decompileSize);
        assertSame(payload, returned);
    }

    // Row 12: decompile IllegalArgumentException maps to McpToolException.
    @Test
    public void decompileIllegalArgumentBecomesToolException() throws Exception {
        File fixture = minimalElf64Fixture();
        fake.decompileThrow = new IllegalArgumentException("Symbol missing");

        JsonObject args = pathArgs(fixture);
        args.addProperty("symbol", "foo");
        try {
            tools(fixture).decompile(args);
            fail("expected McpToolException");
        } catch (McpJson.McpToolException e) {
            assertEquals("Symbol missing", e.getMessage());
        }
    }

    // Row 13: readDartObject parses the hex pool offset.
    @Test
    public void parsesHexPoolOffset() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject payload = new JsonObject();
        payload.addProperty("kind", "object");
        fake.payload = payload;

        JsonObject args = pathArgs(fixture);
        args.addProperty("pool_offset", "0x2a8");
        JsonObject returned = tools(fixture).readDartObject(args);

        assertEquals(680L, fake.poolOffset);
        assertSame(payload, returned);
    }

    // Row 14: readDartString passes a string-kind object through unchanged.
    @Test
    public void passthroughWhenKindIsString() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject payload = new JsonObject();
        payload.addProperty("kind", "string");
        payload.addProperty("pool_offset", "0x2a8");
        payload.addProperty("summary", "x");
        fake.payload = payload;

        JsonObject args = pathArgs(fixture);
        args.addProperty("pool_offset", "0x2a8");
        JsonObject returned = tools(fixture).readDartString(args);

        assertSame(payload, returned);
    }

    // Row 15: readDartString rejects a non-string kind.
    @Test
    public void rejectsNonStringKind() throws Exception {
        File fixture = minimalElf64Fixture();
        JsonObject payload = new JsonObject();
        payload.addProperty("kind", "snapshot");
        payload.addProperty("pool_offset", "0x2a8");
        payload.addProperty("summary", "obj");
        fake.payload = payload;

        JsonObject args = pathArgs(fixture);
        args.addProperty("pool_offset", "0x2a8");
        try {
            tools(fixture).readDartString(args);
            fail("expected McpToolException");
        } catch (McpJson.McpToolException e) {
            assertEquals("Object at 0x2a8 is not a string (kind=snapshot, summary=obj)",
                    e.getMessage());
        }
    }

    // Row 16: the port supplier resolves lazily per call site, never at construction.
    @Test
    public void portIsPerCallSupplierResolvedLazily() throws Exception {
        File fixture = minimalElf64Fixture();
        policy = new McpPathPolicy(folder.getRoot(), "[]");
        fake = new FakeNativeRePort();
        final int[] supplierCalls = {0};
        McpNativeTools tools = new McpNativeTools(new McpToolContext(policy), () -> {
            supplierCalls[0]++;
            return fake;
        });
        assertEquals(0, supplierCalls[0]);

        tools.listFunctions(pathArgs(fixture));
        assertEquals(1, supplierCalls[0]);

        tools.listFunctions(pathArgs(fixture));
        assertEquals(2, supplierCalls[0]);
    }

    /** Recording fake of {@link McpNativeRePort}; mirrors real call inputs. */
    private static final class FakeNativeRePort implements McpNativeRePort {
        int calls;
        JsonObject payload = new JsonObject();

        File inspectFile;
        ElfParser inspectElf;
        JsonObject inspectResult;

        String stringsLabel;
        String stringsFilter;
        int stringsMinLen;
        int stringsOffset;
        int stringsMax;
        IOException stringsThrow;

        int disasmMachine;
        byte[] disasmCode;
        long disasmStartAddr;
        boolean disasmThumb;
        int disasmCount;
        Map<Long, String> disasmByAddr;
        JsonArray disasmList = new JsonArray();

        File cfFile;
        int cfMachine;
        boolean cfThumb;
        String cfLabel;
        String cfSymbol;
        String cfAddr;
        long cfSizeHint;
        List<ElfParser.Symbol> cfAll;
        IllegalArgumentException controlFlowThrow;

        String listFunctionsFilter;
        String listFunctionsQLower;
        int listFunctionsOffset;
        int listFunctionsMax;

        String searchDartCategory;
        String searchDartQLower;
        int searchDartOffset;
        int searchDartMax;

        File decompileFile;
        String decompileLabel;
        String decompileSymbol;
        String decompileAddr;
        long decompileSize;
        IllegalArgumentException decompileThrow;

        long poolOffset;

        @Override
        public void addInspectAnalysis(File file, ElfParser elf, JsonObject result) {
            calls++;
            inspectFile = file;
            inspectElf = elf;
            inspectResult = result;
            result.addProperty("dart_functions", 2);
        }

        @Override
        public JsonArray disassemble(int machine, byte[] code, long startAddr,
                                     boolean thumb, int count, Map<Long, String> byAddr) {
            calls++;
            disasmMachine = machine;
            disasmCode = code;
            disasmStartAddr = startAddr;
            disasmThumb = thumb;
            disasmCount = count;
            disasmByAddr = byAddr;
            return disasmList;
        }

        @Override
        public JsonObject controlFlow(File file, ElfParser elf, String libLabel, int machine,
                                      boolean thumb, String symbolArg, String addrArg,
                                      long sizeHint, List<ElfParser.Symbol> all)
                throws IOException {
            calls++;
            cfFile = file;
            cfMachine = machine;
            cfThumb = thumb;
            cfLabel = libLabel;
            cfSymbol = symbolArg;
            cfAddr = addrArg;
            cfSizeHint = sizeHint;
            cfAll = all;
            if (controlFlowThrow != null) throw controlFlowThrow;
            return payload;
        }

        @Override
        public JsonObject listFunctions(File file, ElfParser elf, String libLabel,
                                        String filter, String qLower, int offset, int max)
                throws IOException {
            calls++;
            listFunctionsFilter = filter;
            listFunctionsQLower = qLower;
            listFunctionsOffset = offset;
            listFunctionsMax = max;
            return payload;
        }

        @Override
        public JsonObject searchDart(File file, ElfParser elf, String libLabel,
                                     String category, String qLower, int offset, int max)
                throws IOException {
            calls++;
            searchDartCategory = category;
            searchDartQLower = qLower;
            searchDartOffset = offset;
            searchDartMax = max;
            return payload;
        }

        @Override
        public JsonObject decompile(File file, ElfParser elf, String libLabel,
                                    String symbolArg, String addrArg, long sizeOverride)
                throws IOException {
            calls++;
            decompileFile = file;
            decompileLabel = libLabel;
            decompileSymbol = symbolArg;
            decompileAddr = addrArg;
            decompileSize = sizeOverride;
            if (decompileThrow != null) throw decompileThrow;
            return payload;
        }

        @Override
        public JsonObject listStrings(File file, ElfParser elf, String libLabel,
                                      String filter, int minLen, int offset, int max)
                throws IOException {
            calls++;
            stringsLabel = libLabel;
            stringsFilter = filter;
            stringsMinLen = minLen;
            stringsOffset = offset;
            stringsMax = max;
            if (stringsThrow != null) throw stringsThrow;
            return payload;
        }

        @Override
        public JsonObject readDartObject(File file, ElfParser elf, String libLabel,
                                         long poolOffsetArg) throws IOException {
            calls++;
            poolOffset = poolOffsetArg;
            return payload;
        }
    }
}