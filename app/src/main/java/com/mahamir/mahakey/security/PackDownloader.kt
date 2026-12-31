package com.mahamir.mahakey.security

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pure URL rules for the optional language-pack downloader (JVM testable).
 * Only HTTPS is accepted; credentials, spaces and non-default ports are not.
 */
object PackUrl {
    const val MAX_LENGTH = 2048
    const val MAX_DOWNLOAD_BYTES = 80L * 1024 * 1024

    /** Returns null when [raw] is acceptable, otherwise an English reason. */
    fun validate(raw: String): String? {
        val u = raw.trim()
        if (u.isEmpty()) return "empty URL"
        if (u.length > MAX_LENGTH) return "URL too long"
        if (u.any { it.isWhitespace() }) return "URL contains spaces"
        if (!u.startsWith("https://", ignoreCase = true)) return "only https URLs are allowed"
        val rest = u.substring("https://".length)
        if (rest.isEmpty()) return "invalid URL"
        val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty()) return "invalid host"
        if (authority.contains('@')) return "credentials in URL are not allowed"
        val host = authority.substringBefore(':')
        if (host.isEmpty() || host.startsWith(".") || host.endsWith(".") || !host.contains('.')) {
            return "invalid host"
        }
        if (host.any { !(it.isLetterOrDigit() || it == '-' || it == '.') }) return "invalid host"
        return null
    }

    fun isHttps(url: URL?): Boolean = url != null && url.protocol.equals("https", ignoreCase = true)
}

/**
 * Downloads one user-requested language pack over HTTPS to a temporary file.
 * Explicit user action only. No data from typing or voice is ever sent.
 */
class PackDownloader(private val tmpFile: File) {
    interface ProgressListener {
        fun onProgress(bytes: Long, total: Long)
    }

    @Volatile private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    /** Returns null on success, or an English error reason. */
    fun download(urlText: String, listener: ProgressListener?): String? {
        val invalid = PackUrl.validate(urlText)
        if (invalid != null) return invalid
        var conn: HttpURLConnection? = null
        return try {
            var url = URL(urlText.trim())
            if (!PackUrl.isHttps(url)) return "only https URLs are allowed"
            var c: HttpURLConnection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/octet-stream, application/zip, */*")
                setRequestProperty("User-Agent", "MAHAKEY/2.0 (Android; offline keyboard pack download)")
            }
            conn = c
            // Follow up to 3 HTTPS redirects only.
            var redirects = 0
            var code = c.responseCode
            while (code in 300..399 && redirects < 3) {
                val loc = c.getHeaderField("Location") ?: return "redirect without location"
                val next = URL(url, loc)
                if (!PackUrl.isHttps(next)) return "redirect to non-https URL blocked"
                c.disconnect()
                url = next
                c = (url.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    requestMethod = "GET"
                }
                conn = c
                code = c.responseCode
                redirects++
            }
            if (code != 200) return "server returned HTTP $code"
            val total = c.contentLengthLong
            if (total > PackUrl.MAX_DOWNLOAD_BYTES) return "file too large"
            if (tmpFile.exists()) tmpFile.delete()
            var written = 0L
            c.inputStream.use { input ->
                FileOutputStream(tmpFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        if (cancelled) return "cancelled"
                        val n = input.read(buf)
                        if (n <= 0) break
                        written += n
                        if (written > PackUrl.MAX_DOWNLOAD_BYTES) return "file too large"
                        out.write(buf, 0, n)
                        if (written - lastReport >= 256 * 1024) {
                            lastReport = written
                            listener?.onProgress(written, total)
                        }
                    }
                }
            }
            if (total > 0 && written != total) return "download incomplete"
            listener?.onProgress(written, if (total > 0) total else written)
            null
        } catch (e: Exception) {
            if (cancelled) "cancelled" else "download failed: ${e.javaClass.simpleName}"
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
            if (cancelled || tmpFile.exists() && tmpFile.length() == 0L) tmpFile.delete()
        }
    }
}
