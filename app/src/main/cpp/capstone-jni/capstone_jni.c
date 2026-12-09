#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include <capstone/capstone.h>

/**
 * Minimal JNI surface over Capstone. Decoding only: a byte buffer goes in and
 * formatted instruction lines come out. Format per line, tab-separated:
 *
 *   addressHex \t size \t mnemonic \t operands
 *
 * One call decodes the whole buffer so callers can page results in memory.
 */

static char *append_text(char *buffer, size_t *used, size_t *capacity,
                         const char *text, size_t length) {
    if (*used + length + 1 > *capacity) {
        size_t next = *capacity == 0 ? 4096 : *capacity;
        while (*used + length + 1 > next) next *= 2;
        char *grown = (char *) realloc(buffer, next);
        if (grown == NULL) {
            free(buffer);
            return NULL;
        }
        buffer = grown;
        *capacity = next;
    }
    memcpy(buffer + *used, text, length);
    *used += length;
    buffer[*used] = '\0';
    return buffer;
}

JNIEXPORT jstring JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeDisasm(
        JNIEnv *env, jclass clazz, jbyteArray code, jlong address,
        jint arch, jint mode) {
    (void) clazz;
    if (code == NULL) return NULL;
    jsize length = (*env)->GetArrayLength(env, code);
    if (length <= 0) return (*env)->NewStringUTF(env, "");

    jbyte *bytes = (*env)->GetByteArrayElements(env, code, NULL);
    if (bytes == NULL) return NULL;

    csh handle;
    if (cs_open((cs_arch) arch, (cs_mode) mode, &handle) != CS_ERR_OK) {
        (*env)->ReleaseByteArrayElements(env, code, bytes, JNI_ABORT);
        return NULL;
    }
    cs_option(handle, CS_OPT_DETAIL, CS_OPT_OFF);
#if defined(CAPSTONE_HAS_X86)
    if ((cs_arch) arch == CS_ARCH_X86) {
        // Intel syntax is what an inspector should show; Capstone defaults to AT&T.
        cs_option(handle, CS_OPT_SYNTAX, CS_OPT_SYNTAX_INTEL);
    }
#endif

    uint64_t base = (uint64_t) address;
    const uint8_t *cursor = (const uint8_t *) bytes;
    size_t remaining = (size_t) length;
    cs_insn *insn = NULL;

    char *out = NULL;
    size_t used = 0;
    size_t capacity = 0;

    while (remaining > 0) {
        size_t decoded = cs_disasm(handle, cursor, remaining, base, 0, &insn);
        if (decoded == 0 || insn == NULL) break;
        for (size_t i = 0; i < decoded; i++) {
            char head[96];
            int head_len = snprintf(head, sizeof(head), "%llx\t%u\t%s\t%s\n",
                                    (unsigned long long) insn[i].address,
                                    insn[i].size,
                                    insn[i].mnemonic,
                                    insn[i].op_str);
            if (head_len <= 0) continue;
            size_t text_len = (size_t) head_len;
            if (text_len >= sizeof(head)) text_len = sizeof(head) - 1;
            out = append_text(out, &used, &capacity, head, text_len);
            if (out == NULL) {
                cs_free(insn, decoded);
                cs_close(&handle);
                (*env)->ReleaseByteArrayElements(env, code, bytes, JNI_ABORT);
                return NULL;
            }
        }
        uint64_t consumed = insn[decoded - 1].address + insn[decoded - 1].size - base;
        cs_free(insn, decoded);
        insn = NULL;
        if (consumed == 0 || consumed > remaining) break;
        cursor += consumed;
        base += consumed;
        remaining -= (size_t) consumed;
    }

    cs_close(&handle);
    (*env)->ReleaseByteArrayElements(env, code, bytes, JNI_ABORT);
    if (out == NULL) return (*env)->NewStringUTF(env, "");
    jstring result = (*env)->NewStringUTF(env, out);
    free(out);
    return result;
}

JNIEXPORT jstring JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeVersion(
        JNIEnv *env, jclass clazz) {
    (void) clazz;
    int major = 0;
    int minor = 0;
    cs_version(&major, &minor);
    char text[32];
    snprintf(text, sizeof(text), "%d.%d", major, minor);
    return (*env)->NewStringUTF(env, text);
}

JNIEXPORT jint JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeArchArm(
        JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return (jint) CS_ARCH_ARM;
}

JNIEXPORT jint JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeArchAarch64(
        JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return (jint) CS_ARCH_ARM64;
}

JNIEXPORT jint JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeArchX86(
        JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return (jint) CS_ARCH_X86;
}

JNIEXPORT jint JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeModeArm(
        JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return (jint) CS_MODE_ARM;
}

JNIEXPORT jint JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeModeThumb(
        JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return (jint) CS_MODE_THUMB;
}

JNIEXPORT jint JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeMode32(
        JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return (jint) CS_MODE_32;
}

JNIEXPORT jint JNICALL
Java_io_github_abdurazaaqmohammed_feature_re_disasm_CapstoneBridge_nativeMode64(
        JNIEnv *env, jclass clazz) {
    (void) env; (void) clazz;
    return (jint) CS_MODE_64;
}
