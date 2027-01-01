"""Focused JVM checks of the real safety gates using small, deterministic Android UI stubs.

This checks callback/lifecycle/countdown wiring, not Android rendering or real privileged I/O.
Run with Python and JDK 21; generated sources/classes stay under app/build/safety-checks.
"""
from pathlib import Path
import os
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
UI_JAVA = ROOT / "mp-ui/src/main/java"
CORE_JAVA = ROOT / "mp-core/src/main/java"
PKG = "io/github/abdurazaaqmohammed/"
SOURCES = [
    UI_JAVA / PKG / "ui/common/util/SafetyConfirmation.java",
    UI_JAVA / PKG / "ui/common/util/DeadManWarningDialog.java",
    UI_JAVA / PKG / "ui/dumper/PartitionSafetyGuard.java",
    UI_JAVA / PKG / "ui/system/shell/ShellSafetyGateDialog.java",
    CORE_JAVA / PKG / "privilege/api/DeadManProtectionManager.java",
    CORE_JAVA / PKG / "privilege/api/SafetyPathResolver.java",
    CORE_JAVA / PKG / "privilege/api/ShellCommandAuditor.java",
]
OUT = ROOT / "app/build/safety-checks/lifecycle-stubs"
STUBS = {
    "androidx/annotation/NonNull.java": "package androidx.annotation; public @interface NonNull {}",
    "androidx/annotation/Nullable.java": "package androidx.annotation; public @interface Nullable {}",
    "android/annotation/SuppressLint.java": "package android.annotation; public @interface SuppressLint { String[] value(); }",
    "android/os/Bundle.java": "package android.os; public class Bundle {}",
    "android/os/Looper.java": """package android.os; public class Looper {
        static final Thread MAIN_THREAD = Thread.currentThread(); static final Looper MAIN = new Looper();
        public static Looper myLooper() { return Thread.currentThread() == MAIN_THREAD ? MAIN : null; }
        public static Looper getMainLooper() { return MAIN; }
    }""",
    "android/os/Handler.java": """package android.os; public class Handler {
        public static boolean reject; public Handler(Looper l) {}
        public boolean post(Runnable r) { if (reject) return false; r.run(); return true; }
    }""",
    "android/os/CountDownTimer.java": """package android.os; public abstract class CountDownTimer {
        public static final java.util.List<CountDownTimer> ALL = new java.util.ArrayList<>();
        public boolean cancelled; public final long millis;
        public CountDownTimer(long m, long interval) { millis=m; ALL.add(this); }
        public CountDownTimer start() { return this; } public void cancel() { cancelled=true; }
        public abstract void onTick(long m); public abstract void onFinish();
        public static void finishAll() { for (var t : new java.util.ArrayList<>(ALL)) if (!t.cancelled) t.onFinish(); }
    }""",
    "android/util/Log.java": "package android.util; public class Log { public static int w(String t,String m,Throwable e) { return 0; } }",
    "android/util/TypedValue.java": "package android.util; public class TypedValue { public static final int COMPLEX_UNIT_DIP=1; public static float applyDimension(int u,float v,Object d) { return v; } }",
    "android/content/res/Resources.java": "package android.content.res; public class Resources { public Object getDisplayMetrics() { return null; } }",
    "android/content/Context.java": """package android.content; public class Context {
        public String getString(int id, Object... args) { return Integer.toString(id); }
        public android.content.res.Resources getResources() { return new android.content.res.Resources(); }
    }""",
    "android/content/SharedPreferences.java": """package android.content; public class SharedPreferences {
        public boolean getBoolean(String k,boolean fallback) { return fallback; }
        public SharedPreferences edit() { return this; } public SharedPreferences putBoolean(String k, boolean v) { return this; } public void apply() {}
    }""",
    "androidx/preference/PreferenceManager.java": """package androidx.preference; public class PreferenceManager {
        public static android.content.SharedPreferences getDefaultSharedPreferences(android.content.Context c) { return new android.content.SharedPreferences(); }
    }""",
    "android/app/Application.java": """package android.app; public class Application {
        public final java.util.List<ActivityLifecycleCallbacks> listeners = new java.util.ArrayList<>();
        public void registerActivityLifecycleCallbacks(ActivityLifecycleCallbacks c) { listeners.add(c); }
        public void unregisterActivityLifecycleCallbacks(ActivityLifecycleCallbacks c) { listeners.remove(c); }
        public void destroy(Activity a) { a.alive=false; for (var c : new java.util.ArrayList<>(listeners)) c.onActivityDestroyed(a); }
        public interface ActivityLifecycleCallbacks {
            void onActivityCreated(Activity a, android.os.Bundle b); void onActivityStarted(Activity a);
            void onActivityResumed(Activity a); void onActivityPaused(Activity a); void onActivityStopped(Activity a);
            void onActivitySaveInstanceState(Activity a, android.os.Bundle b); void onActivityDestroyed(Activity a);
        }
    }""",
    "android/app/Activity.java": "package android.app; public class Activity extends android.content.Context { public volatile boolean alive=true; private final Application app=new Application(); public Application getApplication() { return app; } }",
    "android/graphics/Color.java": "package android.graphics; public class Color { public static final int WHITE=1,LTGRAY=2; public static int parseColor(String s) { return 0; } }",
    "android/graphics/Typeface.java": "package android.graphics; public class Typeface { public static final Typeface DEFAULT_BOLD=new Typeface(),MONOSPACE=new Typeface(); }",
    "android/graphics/drawable/GradientDrawable.java": "package android.graphics.drawable; public class GradientDrawable { public void setCornerRadius(float f) {} public void setColor(int c) {} }",
    "android/widget/TextView.java": """package android.widget; public class TextView {
        protected CharSequence text=""; public TextView(android.content.Context c) {}
        public void setPadding(int a,int b,int c,int d) {} public void setTextSize(float s) {}
        public void setTypeface(android.graphics.Typeface t) {} public void setTextColor(int c) {}
        public void setBackground(Object o) {} public void setText(CharSequence s) { text=s; }
        public void setText(int i) { text=Integer.toString(i); } public CharSequence getText() { return text; }
    }""",
    "android/widget/Button.java": """package android.widget; public class Button extends TextView {
        private boolean enabled=true; public Button(android.content.Context c) { super(c); }
        public void setEnabled(boolean e) { enabled=e; } public boolean isEnabled() { return enabled; }
        public void setAlpha(float f) {} public void setOnClickListener(java.util.function.Consumer<Button> c) {}
    }""",
    "android/widget/CheckBox.java": """package android.widget; public class CheckBox extends Button {
        private boolean checked; private java.util.function.BiConsumer<CheckBox,Boolean> listener;
        public CheckBox(android.content.Context c) { super(c); } public boolean isChecked() { return checked; }
        public void setChecked(boolean c) { checked=c; if (listener!=null) listener.accept(this,c); }
        public void setOnCheckedChangeListener(java.util.function.BiConsumer<CheckBox,Boolean> l) { listener=l; }
    }""",
    "android/widget/LinearLayout.java": """package android.widget; public class LinearLayout {
        public static final int VERTICAL=1; public LinearLayout(android.content.Context c) {}
        public void setOrientation(int i) {} public void setPadding(int a,int b,int c,int d) {} public void addView(Object v) {}
    }""",
    "android/widget/ScrollView.java": "package android.widget; public class ScrollView { public ScrollView(android.content.Context c) {} public void addView(Object v) {} }",
    "androidx/appcompat/app/AlertDialog.java": """package androidx.appcompat.app; public class AlertDialog {
        public static final int BUTTON_POSITIVE=-1,BUTTON_NEGATIVE=-2,BUTTON_NEUTRAL=-3;
        public static volatile AlertDialog last; public static volatile java.util.concurrent.CountDownLatch shown=new java.util.concurrent.CountDownLatch(1);
        public static boolean failShow; private boolean showing,dismissed;
        public java.util.function.Consumer<AlertDialog> onShow,onDismiss,onCancel;
        public java.util.function.BiConsumer<AlertDialog,Integer> positive,negative;
        private final android.widget.Button pos=new android.widget.Button(null),neutral=new android.widget.Button(null);
        public android.widget.Button getButton(int i) { return i==BUTTON_NEUTRAL ? neutral : pos; }
        public void setOnShowListener(java.util.function.Consumer<AlertDialog> l) { onShow=l; }
        public void setOnDismissListener(java.util.function.Consumer<AlertDialog> l) { onDismiss=l; }
        public void setOnCancelListener(java.util.function.Consumer<AlertDialog> l) { onCancel=l; }
        public boolean isShowing() { return showing; }
        public void show() { if (failShow) { failShow=false; throw new IllegalStateException("bad window"); }
            showing=true; last=this; if (onShow!=null) onShow.accept(this); shown.countDown(); }
        public void dismiss() { showing=false; if (dismissed) return; dismissed=true; if(onDismiss!=null) onDismiss.accept(this); }
        public void forcePositive() { if (positive!=null) positive.accept(this,0); dismiss(); }
        public void cancel() { if(onCancel!=null) onCancel.accept(this); dismiss(); }
    }""",
    "com/google/android/material/color/MaterialColors.java": "package com.google.android.material.color; public class MaterialColors { public static int getColor(Object c,int attr,int fallback) { return fallback; } }",
    "com/google/android/material/dialog/MaterialAlertDialogBuilder.java": """package com.google.android.material.dialog;
    import androidx.appcompat.app.AlertDialog; public class MaterialAlertDialogBuilder {
        public static boolean failConstruction; private final AlertDialog dialog=new AlertDialog();
        public MaterialAlertDialogBuilder(android.content.Context c) { if(failConstruction) { failConstruction=false; throw new IllegalStateException("theme failure"); } }
        public MaterialAlertDialogBuilder setIcon(int i) { return this; }
        public MaterialAlertDialogBuilder setTitle(int i) { return this; } public MaterialAlertDialogBuilder setTitle(CharSequence s) { return this; }
        public MaterialAlertDialogBuilder setMessage(CharSequence s) { return this; }
        public MaterialAlertDialogBuilder setView(Object o) { return this; } public MaterialAlertDialogBuilder setCancelable(boolean b) { return this; }
        public MaterialAlertDialogBuilder setPositiveButton(int i,java.util.function.BiConsumer<AlertDialog,Integer> c) { dialog.positive=c; return this; }
        public MaterialAlertDialogBuilder setPositiveButton(CharSequence s,java.util.function.BiConsumer<AlertDialog,Integer> c) { dialog.positive=c; return this; }
        public MaterialAlertDialogBuilder setNegativeButton(int i,java.util.function.BiConsumer<AlertDialog,Integer> c) { dialog.negative=c; return this; }
        public MaterialAlertDialogBuilder setNeutralButton(int i,java.util.function.BiConsumer<AlertDialog,Integer> c) { return this; }
        public AlertDialog create() { return dialog; } public AlertDialog show() { dialog.show(); return dialog; }
    }""",
    PKG + "util/misc/AppExecutors.java": """package io.github.abdurazaaqmohammed.util.misc; public class AppExecutors {
        public static boolean isActivityAlive(android.app.Activity a) { return a!=null && a.alive; }
        public static java.util.concurrent.Executor io() { return Runnable::run; }
    }""",
    PKG + "ui/common/util/DialogUtil.java": """package io.github.abdurazaaqmohammed.ui.common.util; public class DialogUtil {
        public static boolean fail; public static void keepButtonsHorizontal(Object o) { if (fail) { fail=false; throw new IllegalStateException("onShow failure"); } }
    }""",
    PKG + "feature/system/DeadManProtectedRulesDialog.java": "package io.github.abdurazaaqmohammed.feature.system; public class DeadManProtectedRulesDialog { public static void show(android.app.Activity a) {} }",
}

HARNESS = r"""
import android.app.Activity;
import android.os.CountDownTimer;
import android.widget.CheckBox;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.abdurazaaqmohammed.ui.dumper.PartitionSafetyGuard;
import io.github.abdurazaaqmohammed.ui.system.shell.ShellSafetyGateDialog;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.ui.common.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class SafetyLifecycleHarness {
    static int checks;
    static void check(boolean ok,String label) { if(!ok) throw new AssertionError(label); checks++; }
    static void gate(int kind,Activity activity,AtomicInteger mutations,AtomicInteger cancelled) {
        Runnable backend=() -> { mutations.incrementAndGet(); mutations.incrementAndGet(); };
        if(kind==0) DeadManWarningDialog.confirmReport(activity,
            DeadManProtectionManager.assessFileOperation(DeadManProtectionManager.OperationType.DELETE,"/system/app",true),
            "proceed",backend,cancelled::incrementAndGet);
        if(kind==1) ShellSafetyGateDialog.confirmExecution(activity,"rm -rf /system/app","/sdcard",backend,cancelled::incrementAndGet);
        if(kind==2) PartitionSafetyGuard.confirmMount(activity,new java.io.File("/dev/block/dm-0") {
            @Override public String getAbsolutePath() { return "/dev/block/dm-0"; }
        },backend,cancelled::incrementAndGet);
    }
    public static void main(String[] args) throws Exception {
        android.os.Looper.getMainLooper();
        for(int kind=0;kind<3;kind++) {
            for(int failure=0;failure<3;failure++) {
                Activity a=new Activity(); AtomicInteger mutations=new AtomicInteger(),cancelled=new AtomicInteger();
                if(failure==0) MaterialAlertDialogBuilder.failConstruction=true;
                if(failure==1) AlertDialog.failShow=true;
                if(failure==2) DialogUtil.fail=true;
                gate(kind,a,mutations,cancelled);
                check(mutations.get()==0 && cancelled.get()==1,"show failure cancels once: "+kind+"/"+failure);
                check(a.getApplication().listeners.isEmpty(),"failed display unregisters lifecycle callback");
            }
            Activity a=new Activity(); AtomicInteger mutations=new AtomicInteger(),cancelled=new AtomicInteger();
            gate(kind,a,mutations,cancelled); AlertDialog dialog=AlertDialog.last;
            check(!dialog.getButton(-1).isEnabled(),"countdown initially blocks confirmation");
            CountDownTimer.finishAll(); check(dialog.getButton(-1).isEnabled(),"countdown unlocks confirmation");
            a.getApplication().destroy(a); dialog.forcePositive(); dialog.cancel();
            check(mutations.get()==0 && cancelled.get()==1,"destroy/dismiss/late positive cancel once without any backend attempt");
            check(!dialog.isShowing() && a.getApplication().listeners.isEmpty(),"destroy dismisses and unregisters");
            a=new Activity(); mutations=new AtomicInteger(); cancelled=new AtomicInteger();
            gate(kind,a,mutations,cancelled); dialog=AlertDialog.last;
            CountDownTimer.finishAll(); dialog.forcePositive(); dialog.cancel(); a.getApplication().destroy(a);
            check(mutations.get()==2 && cancelled.get()==0,"one approval covers primary/fallback, dismiss never decides twice");
            a=new Activity(); mutations=new AtomicInteger(); cancelled=new AtomicInteger();
            gate(kind,a,mutations,cancelled); dialog=AlertDialog.last; a.alive=false; dialog.forcePositive();
            check(mutations.get()==0 && cancelled.get()==1,"positive checks activity alive at final boundary");
        }
        Activity flash=new Activity(); AlertDialog dialog=new AlertDialog(); dialog.show(); CheckBox ack=new CheckBox(flash);
        PartitionSafetyGuard.attachFlashCountdown(flash,dialog,java.util.List.of("/dev/block/dm-0"),null,ack);
        ack.setChecked(true); check(!dialog.getButton(-1).isEnabled(),"ack does not bypass countdown");
        ack.setChecked(false); CountDownTimer.finishAll(); check(!dialog.getButton(-1).isEnabled(),"countdown does not bypass ack");
        ack.setChecked(true); check(dialog.getButton(-1).isEnabled(),"ack plus countdown enables flash");
        ack.setChecked(false); check(!dialog.getButton(-1).isEnabled(),"revoking ack blocks flash");
        flash.getApplication().destroy(flash); check(!dialog.isShowing(),"destroy dismisses inline flash guard");
        Activity waiting=new Activity(); AtomicBoolean result=new AtomicBoolean(true); AlertDialog.shown=new CountDownLatch(1);
        Thread worker=new Thread(() -> result.set(DeadManWarningDialog.awaitConfirmFileOp(waiting,
            DeadManProtectionManager.OperationType.DELETE,java.util.List.of("/system/app"),true)));
        worker.start(); check(AlertDialog.shown.await(2,TimeUnit.SECONDS),"worker displayed warning");
        waiting.getApplication().destroy(waiting); worker.join(2000);
        check(!worker.isAlive() && !result.get(),"destruction releases blocking waiter without confirmation");
        Activity failedWindow=new Activity(); AtomicBoolean failedResult=new AtomicBoolean(true); AlertDialog.failShow=true;
        Thread failedWorker=new Thread(() -> failedResult.set(DeadManWarningDialog.awaitConfirmFileOp(failedWindow,
            DeadManProtectionManager.OperationType.DELETE,java.util.List.of("/system/app"),true)));
        failedWorker.start(); failedWorker.join(2000);
        check(!failedWorker.isAlive() && !failedResult.get(),"failed dialog display releases blocking waiter without confirmation");
        Activity rejected=new Activity(); AtomicInteger cancelled=new AtomicInteger(); android.os.Handler.reject=true;
        Thread posting=new Thread(() -> SafetyConfirmation.start(rejected,() -> { throw new AssertionError("mutation"); },cancelled::incrementAndGet,c -> c.proceed()));
        posting.start(); posting.join(2000); android.os.Handler.reject=false;
        check(!posting.isAlive() && cancelled.get()==1,"failed UI post cancels once");
        Activity dead=new Activity(); dead.alive=false;
        check(DeadManWarningDialog.guardSystemWrite(dead,null,false,() -> { throw new AssertionError("mutation"); }),
            "dead editor save is consumed even without staged target");
        System.out.println("PASS "+checks+" lifecycle/show-failure/countdown/ack/waiter checks (deterministic Android UI stubs; no privileged I/O)");
    }
}
"""


def main():
    text = "\n".join(source.read_text(encoding="utf-8") for source in SOURCES)
    strings = sorted(set(re.findall(r"(?<!android\.)R\.string\.(\w+)", text)))
    attrs = sorted(set(re.findall(r"com\.google\.android\.material\.R\.attr\.(\w+)", text)))
    STUBS[PKG + "MPManager/R.java"] = "package io.github.abdurazaaqmohammed.MPManager; public class R { public static class string { " + " ".join(f"public static final int {s}={i+1};" for i, s in enumerate(strings)) + " } }"
    STUBS["com/google/android/material/R.java"] = "package com.google.android.material; public class R { public static class attr { " + " ".join(f"public static final int {s}={i+1};" for i, s in enumerate(attrs)) + " } }"
    STUBS["android/R.java"] = "package android; public class R { public static class string { public static final int ok=1,cancel=2; } public static class drawable { public static final int ic_dialog_alert=1; } }"
    STUBS["SafetyLifecycleHarness.java"] = HARNESS
    paths = []
    for name, source in STUBS.items():
        path = OUT / "src" / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(source, encoding="utf-8")
        paths.append(path)
    classes = OUT / "classes"
    classes.mkdir(parents=True, exist_ok=True)
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    subprocess.run([str(jdk / "javac"), "-encoding", "UTF-8", "--release", "17", "-d", str(classes),
                    *map(str, paths), *map(str, SOURCES)], check=True)
    subprocess.run([str(jdk / "java"), "-cp", str(classes), "SafetyLifecycleHarness"], check=True)


if __name__ == "__main__":
    main()
