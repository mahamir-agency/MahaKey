package com.mahamir.mahakey.speech

/**
 * JNI bridge to the bundled TinyASR native library (Apache-2.0, see THIRD_PARTY_NOTICES.md).
 * All recognition runs on the device; nothing here uses a network.
 */
object TinyAsrNative {
    init {
        System.loadLibrary("mahakey_asr")
    }

    @JvmStatic external fun nativeVersion(): Int
    @JvmStatic external fun nativeLoad(asrPath: String, vadPath: String, threads: Int): Long
    @JvmStatic external fun nativeLastError(): ByteArray?
    @JvmStatic external fun nativeSetPara(models: Long, paraPath: String): Int
    @JvmStatic external fun nativeFree(models: Long)
    @JvmStatic external fun nativeLangCount(models: Long): Int
    @JvmStatic external fun nativeLangAt(models: Long, index: Int): ByteArray?
    @JvmStatic external fun nativeSessionNew(models: Long, lang: String, beam: Int, lowCpu: Int): Long
    @JvmStatic external fun nativeSessionPush(session: Long, pcm: FloatArray, offset: Int, length: Int): ByteArray?
    @JvmStatic external fun nativeSessionFinish(session: Long): ByteArray?
    @JvmStatic external fun nativeSessionLang(session: Long): ByteArray?
    @JvmStatic external fun nativeSessionFree(session: Long)

    fun lastErrorString(): String = nativeLastError()?.toString(Charsets.UTF_8) ?: "unknown error"
    fun langAt(models: Long, index: Int): String? = nativeLangAt(models, index)?.toString(Charsets.UTF_8)
    fun sessionLang(session: Long): String? = nativeSessionLang(session)?.toString(Charsets.UTF_8)
    fun sessionPush(session: Long, pcm: FloatArray, offset: Int, length: Int): String? =
        nativeSessionPush(session, pcm, offset, length)?.toString(Charsets.UTF_8)
    fun sessionFinish(session: Long): String? =
        nativeSessionFinish(session)?.toString(Charsets.UTF_8)
}
