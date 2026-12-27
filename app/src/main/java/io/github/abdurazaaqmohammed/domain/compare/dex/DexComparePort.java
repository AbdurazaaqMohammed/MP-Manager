package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;

/** DEX comparison session factory plus smali option and line-diff helpers. */
public interface DexComparePort {

    DexCompareSession createSession();

    DexCompareSession createSession(DexCompareOptions options);

    String displayName(String type);

    String entryPathForClass(String type);

    List<LineDiff> buildDiffLines(String left, String right, DexCompareOptions options,
                                  boolean arscMode, LineIgnoreMode ignoreMode,
                                  boolean matchCase);

    boolean ignorable(DexCompareOptions options, String line);

    String canonicalize(DexCompareOptions options, String line);

    boolean smaliEqual(DexCompareOptions options, String a, String b);

    List<String> significantLines(DexCompareOptions options, String smali);
}
