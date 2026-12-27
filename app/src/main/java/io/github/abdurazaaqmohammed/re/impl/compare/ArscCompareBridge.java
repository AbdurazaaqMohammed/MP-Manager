package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscCompareOptions;
import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscComparePort;
import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscCompareSession;
import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscComparedEntry;
import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.re.apk.ArscCompareEngine;

/** Bridge from {@link ArscComparePort} and {@link ArscCompareSession} to {@link ArscCompareEngine}. */
public class ArscCompareBridge implements ArscComparePort {

    public ArscCompareBridge() {
    }

    public ArscCompareBridge(Context context) {
    }

    @Override
    public ArscCompareSession createSession() {
        return new ArscSessionHandle(new ArscCompareEngine());
    }

    @Override
    public ArscCompareSession createSession(ArscCompareOptions options) {
        return new ArscSessionHandle(new ArscCompareEngine(toEngineOptions(options)));
    }

    private static ArscCompareEngine.Options toEngineOptions(ArscCompareOptions options) {
        if (options == null) return new ArscCompareEngine.Options();
        return new ArscCompareEngine.Options(options.ignoreResourceIds, options.includeTypeInfo,
                options.includeStringPool);
    }

    private static final class ArscSessionHandle implements ArscCompareSession {
        private final ArscCompareEngine engine;

        ArscSessionHandle(ArscCompareEngine engine) {
            this.engine = engine;
        }

        @Override
        public void setOptions(ArscCompareOptions options) {
            engine.setOptions(toEngineOptions(options));
        }

        @Override
        public void loadLeft(File file, CompareProgress progress) throws IOException {
            engine.loadLeft(file, progress == null ? null : progress::onProgress);
        }

        @Override
        public void loadRight(File file, CompareProgress progress) throws IOException {
            engine.loadRight(file, progress == null ? null : progress::onProgress);
        }

        @Override
        public List<ArscComparedEntry> computeDifferences(CompareProgress progress) throws Exception {
            List<ArscCompareEngine.ComparedEntry> computed =
                    engine.computeDifferences(progress == null ? null : progress::onProgress);
            List<ArscComparedEntry> out = new ArrayList<>(computed.size());
            for (ArscCompareEngine.ComparedEntry entry : computed) {
                out.add(new ArscComparedEntry(entry.path,
                        ArscComparedEntry.Status.valueOf(entry.status.name())));
            }
            return out;
        }

        @Override
        public String leftText(String path) {
            return engine.textLeft(path);
        }

        @Override
        public String rightText(String path) {
            return engine.textRight(path);
        }

        @Override
        public void release() {
            engine.release();
        }

        @Override
        public void close() {
            engine.release();
        }
    }
}
