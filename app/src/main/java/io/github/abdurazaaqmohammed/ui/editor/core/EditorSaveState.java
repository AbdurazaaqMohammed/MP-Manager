package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Intent;

import androidx.lifecycle.ViewModel;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Owns an in-flight save and its result independently of an Activity instance.
 * State and observers live on the main thread; completion waits for the next
 * started editor if recreation leaves a gap with no observer.
 */
public class EditorSaveState extends ViewModel {
    public interface Work {
        Intent save() throws Exception;
    }

    public static final class Completion {
        public final Exception error;
        public final boolean finishAfterSave;
        private final Runnable onSaved;

        private Completion(Exception error, boolean finishAfterSave, Runnable onSaved) {
            this.error = error;
            this.finishAfterSave = finishAfterSave;
            this.onSaved = onSaved;
        }

        public void notifySaved() {
            if (error == null && onSaved != null) onSaved.run();
        }
    }

    // An instance dependency also lets instrumentation hold a save across recreation.
    private Executor executor = AppExecutors.io();
    private Intent result;
    private boolean saving;
    private Completion completion;
    private Runnable observer;
    private volatile Future<?> inFlight;
    private volatile boolean cancelled;

    public Intent result() {
        return result;
    }

    public void restoreResult(Intent restored) {
        // A save may have completed after the old Activity saved a null/older result.
        if (result == null) result = restored;
    }

    public boolean isSaving() {
        return saving;
    }

    public void attach(Runnable observer) {
        this.observer = observer;
        observer.run();
    }

    public void detach(Runnable observer) {
        if (this.observer == observer) this.observer = null;
    }

    public Completion takeCompletion() {
        Completion ready = completion;
        completion = null;
        return ready;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void cancel() {
        cancelled = true;
        Future<?> future = inFlight;
        if (future != null) future.cancel(true);
    }

    public void start(Work work, Runnable onSaved, boolean finishAfterSave) {
        if (saving) return;
        saving = true;
        cancelled = false;
        inFlight = null;
        if (observer != null) observer.run();
        Runnable task = () -> {
            Intent saved = null;
            Exception failure = null;
            try {
                saved = work.save();
            } catch (Exception error) {
                failure = error;
            }
            inFlight = null;
            Intent savedResult = saved;
            Exception saveError = failure;
            AppExecutors.mainHandler().post(() -> {
                if (saveError == null) result = savedResult;
                saving = false;
                completion = new Completion(saveError, finishAfterSave, onSaved);
                if (observer != null) observer.run();
            });
        };
        if (executor instanceof ExecutorService) {
            inFlight = ((ExecutorService) executor).submit(task);
        } else {
            executor.execute(task);
        }
    }

    @Override
    protected void onCleared() {
        observer = null;
        cancel();
    }
}
