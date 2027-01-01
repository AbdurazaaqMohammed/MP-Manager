package io.github.abdurazaaqmohammed.re.elf;

import java.util.HashMap;
import java.util.Map;

/**
 * Maps standard 64-bit Android NDK JNINativeInterface byte offsets
 * (slot * 8) to JNIEnv function names for inline disassembly and decompile
 * annotations.
 */
public final class JniEnvTable {
    private static final Map<Integer, String> OFFSETS_64 = new HashMap<>();

    static {
        // Core JNINativeInterface table slots (64-bit: offset = index * 8).
        put(4, "GetVersion");
        put(5, "DefineClass");
        put(6, "FindClass");
        put(7, "FromReflectedMethod");
        put(8, "FromReflectedField");
        put(10, "GetSuperclass");
        put(11, "IsAssignableFrom");
        put(13, "Throw");
        put(14, "ThrowNew");
        put(15, "ExceptionOccurred");
        put(16, "ExceptionDescribe");
        put(17, "ExceptionClear");
        put(18, "FatalError");
        put(19, "PushLocalFrame");
        put(20, "PopLocalFrame");
        put(21, "NewGlobalRef");
        put(22, "DeleteGlobalRef");
        put(23, "DeleteLocalRef");
        put(24, "IsSameObject");
        put(25, "NewLocalRef");
        put(26, "EnsureLocalCapacity");
        put(27, "AllocObject");
        put(28, "NewObject");
        put(30, "NewObjectA");
        put(31, "GetObjectClass");
        put(32, "IsInstanceOf");
        put(33, "GetMethodID");
        put(34, "CallObjectMethod");
        put(37, "CallBooleanMethod");
        put(46, "CallIntMethod");
        put(49, "CallLongMethod");
        put(61, "CallVoidMethod");
        put(94, "GetFieldID");
        put(95, "GetObjectField");
        put(96, "GetBooleanField");
        put(100, "GetIntField");
        put(101, "GetLongField");
        put(104, "SetObjectField");
        put(105, "SetBooleanField");
        put(109, "SetIntField");
        put(110, "SetLongField");
        put(113, "GetStaticMethodID");
        put(114, "CallStaticObjectMethod");
        put(117, "CallStaticBooleanMethod");
        put(126, "CallStaticIntMethod");
        put(129, "CallStaticLongMethod");
        put(141, "CallStaticVoidMethod");
        put(144, "GetStaticFieldID");
        put(145, "GetStaticObjectField");
        put(154, "SetStaticObjectField");
        put(163, "NewString");
        put(164, "GetStringLength");
        put(165, "GetStringChars");
        put(166, "ReleaseStringChars");
        put(167, "NewStringUTF");
        put(168, "GetStringUTFLength");
        put(169, "GetStringUTFChars");
        put(170, "ReleaseStringUTFChars");
        put(171, "GetArrayLength");
        put(172, "NewObjectArray");
        put(173, "GetObjectArrayElement");
        put(174, "SetObjectArrayElement");
        put(176, "NewByteArray");
        put(184, "GetByteArrayElements");
        put(192, "ReleaseByteArrayElements");
        put(215, "RegisterNatives");
        put(216, "UnregisterNatives");
        put(219, "GetJavaVM");
        put(228, "ExceptionCheck");
        put(229, "NewDirectByteBuffer");
        put(230, "GetDirectBufferAddress");
        put(231, "GetDirectBufferCapacity");
    }

    private static void put(int slot, String name) {
        OFFSETS_64.put(slot * 8, name);
    }

    private JniEnvTable() {}

    public static String lookup64(long byteOffset) {
        if (byteOffset < 0 || byteOffset > 4096) return null;
        return OFFSETS_64.get((int) byteOffset);
    }
}
