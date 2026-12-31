/*
 * MAHAKEY - JNI glue for TinyASR (https://github.com/dkaraush/tinyasr, Apache-2.0).
 * Thin wrapper only: all recognition is done by the upstream TinyASR library.
 * The library returns UTF-8 JSON; it is passed to Kotlin as byte[] to avoid
 * modified-UTF-8 issues with non-Latin scripts.
 */
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include "tinyasr.h"

static char g_err[512];

static jbyteArray to_bytes(JNIEnv *env, const char *s) {
    if (s == NULL) return NULL;
    size_t n = strlen(s);
    jbyteArray out = (*env)->NewByteArray(env, (jsize) n);
    if (out != NULL && n > 0) {
        (*env)->SetByteArrayRegion(env, out, 0, (jsize) n, (const jbyte *) s);
    }
    return out;
}

JNIEXPORT jint JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeVersion(JNIEnv *env, jclass cls) {
    (void) env; (void) cls;
    return (jint) tinyasr_version();
}

/* Loads model files from disk. path arguments are ASCII/UTF-8 file paths. */
JNIEXPORT jlong JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeLoad(JNIEnv *env, jclass cls,
                                                         jstring asrPath, jstring vadPath,
                                                         jint threads) {
    (void) cls;
    if (asrPath == NULL || vadPath == NULL) return 0;
    const char *asr = (*env)->GetStringUTFChars(env, asrPath, NULL);
    const char *vad = (*env)->GetStringUTFChars(env, vadPath, NULL);
    g_err[0] = 0;
    tinyasr_models *m = tinyasr_load_file(asr, vad, g_err, sizeof g_err);
    if (m != NULL && threads > 0) {
        tinyasr_set_threads(m, (uint32_t) threads);
    }
    (*env)->ReleaseStringUTFChars(env, asrPath, asr);
    (*env)->ReleaseStringUTFChars(env, vadPath, vad);
    return (jlong) (intptr_t) m;
}

JNIEXPORT jbyteArray JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeLastError(JNIEnv *env, jclass cls) {
    (void) cls;
    return to_bytes(env, g_err);
}

/* Optional paragraph model (.tpar). Returns 1 on success, 0 on failure. */
JNIEXPORT jint JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeSetPara(JNIEnv *env, jclass cls,
                                                            jlong models, jstring paraPath) {
    (void) cls;
    if (models == 0 || paraPath == NULL) return 0;
    const char *p = (*env)->GetStringUTFChars(env, paraPath, NULL);
    g_err[0] = 0;
    int ok = tinyasr_set_para_file((tinyasr_models *) (intptr_t) models, p, g_err, sizeof g_err);
    (*env)->ReleaseStringUTFChars(env, paraPath, p);
    return (jint) ok;
}

JNIEXPORT void JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeFree(JNIEnv *env, jclass cls, jlong models) {
    (void) env; (void) cls;
    if (models != 0) tinyasr_free((tinyasr_models *) (intptr_t) models);
}

JNIEXPORT jint JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeLangCount(JNIEnv *env, jclass cls, jlong models) {
    (void) env; (void) cls;
    return (jint) tinyasr_lang_count((const tinyasr_models *) (intptr_t) models);
}

JNIEXPORT jbyteArray JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeLangAt(JNIEnv *env, jclass cls,
                                                           jlong models, jint index) {
    (void) cls;
    return to_bytes(env, tinyasr_lang((const tinyasr_models *) (intptr_t) models, (uint32_t) index));
}

/* Live streaming session. beam: 0 = library default (4). lowCpu: 0/1. */
JNIEXPORT jlong JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeSessionNew(JNIEnv *env, jclass cls,
                                                               jlong models, jstring lang,
                                                               jint beam, jint lowCpu) {
    (void) cls;
    if (models == 0 || lang == NULL) return 0;
    const char *l = (*env)->GetStringUTFChars(env, lang, NULL);
    g_err[0] = 0;
    tinyasr_session *s = tinyasr_session_new((const tinyasr_models *) (intptr_t) models, l, NULL,
                                             (uint32_t) beam, (int) lowCpu, g_err, sizeof g_err);
    (*env)->ReleaseStringUTFChars(env, lang, l);
    return (jlong) (intptr_t) s;
}

/* Pushes mono float PCM (16 kHz, [-1,1]). Returns JSON events (UTF-8) or NULL. */
JNIEXPORT jbyteArray JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeSessionPush(JNIEnv *env, jclass cls,
                                                                jlong session, jfloatArray pcm,
                                                                jint offset, jint length) {
    (void) cls;
    if (session == 0 || pcm == NULL || length <= 0) return NULL;
    float *buf = (float *) malloc((size_t) length * sizeof(float));
    if (buf == NULL) return NULL;
    (*env)->GetFloatArrayRegion(env, pcm, offset, length, buf);
    const char *out = tinyasr_session_push((tinyasr_session *) (intptr_t) session, buf, (size_t) length);
    jbyteArray res = to_bytes(env, out);
    free(buf);
    return res;
}

JNIEXPORT jbyteArray JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeSessionFinish(JNIEnv *env, jclass cls,
                                                                  jlong session) {
    (void) cls;
    if (session == 0) return NULL;
    const char *out = tinyasr_session_finish((tinyasr_session *) (intptr_t) session);
    return to_bytes(env, out);
}

JNIEXPORT jbyteArray JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeSessionLang(JNIEnv *env, jclass cls,
                                                                jlong session) {
    (void) cls;
    if (session == 0) return NULL;
    return to_bytes(env, tinyasr_session_lang((tinyasr_session *) (intptr_t) session));
}

JNIEXPORT void JNICALL
Java_com_mahamir_mahakey_speech_TinyAsrNative_nativeSessionFree(JNIEnv *env, jclass cls, jlong session) {
    (void) env; (void) cls;
    if (session != 0) tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}
