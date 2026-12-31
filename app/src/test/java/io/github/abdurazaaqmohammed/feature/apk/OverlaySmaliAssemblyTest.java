package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.domain.apk.OverlayMediaSmali;

import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Assembles generated smali with the real dexlib2 assembler (the same code
 * path the on-device injector uses via FastDexPatch). The string audit in
 * OverlaySmaliAuditTest cannot catch assembler-level errors such as an
 * invoke exceeding the 5-register format-35c limit, which previously made
 * "insert dialog with audio" fail with "Failed to assemble patched classes".
 */
public class OverlaySmaliAssemblyTest {

    private static final String AUDIO = "Lcom/example/TestActivity$mpAudio;";

    @Test
    public void audioPlayerSmaliAssembles() throws Exception {
        File dir = Files.createTempDirectory("mp-audio-smali").toFile();
        File smaliFile = new File(dir, "TestActivity$mpAudio.smali");
        Files.write(smaliFile.toPath(),
                OverlayMediaSmali.audioPlayerSmali(AUDIO).getBytes(StandardCharsets.UTF_8));
        File outDex = new File(dir, "out.dex");

        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = outDex.getPath();
        options.apiLevel = 28;

        PrintStream oldErr = System.err;
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        boolean ok;
        try {
            System.setErr(new PrintStream(errBuf, true, StandardCharsets.UTF_8));
            ok = Smali.assemble(options, smaliFile.getPath());
        } finally {
            System.setErr(oldErr);
        }
        String captured = new String(errBuf.toByteArray(), StandardCharsets.UTF_8);
        assertTrue("smali assembly failed:\n" + captured, ok && outDex.isFile() && outDex.length() > 0);
    }
}
