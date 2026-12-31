package com.mahamir.mahakey.security

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackRulesTest {
    private fun manifest(
        id: String = "fr-pack",
        lang: String = "fr",
        modelFile: String = "fr.tzf",
        format: String = "tzf",
        sha: String = "a".repeat(64),
        size: Long = 4
    ): String = JSONObject()
        .put("manifestVersion", 1)
        .put("id", id)
        .put("language", lang)
        .put("displayName", "French")
        .put("modelFile", modelFile)
        .put("modelFormat", format)
        .put("modelVersion", "1")
        .put("sha256", sha)
        .put("sizeBytes", size)
        .put("license", "Apache-2.0")
        .toString()

    @Test fun validManifestIsAccepted() {
        val r = PackRules.validateManifest(manifest())
        assertTrue(r is PackValidation.Valid)
    }

    @Test fun traversalFileNamesAreRejected() {
        assertTrue(PackRules.validateManifest(manifest(modelFile = "../evil.tzf")) is PackValidation.Invalid)
        assertTrue(PackRules.validateManifest(manifest(modelFile = "sub/dir.tzf")) is PackValidation.Invalid)
        assertFalse(PackRules.isSafeEntryName("../evil"))
        assertFalse(PackRules.isSafeEntryName("/abs/path"))
        assertFalse(PackRules.isSafeEntryName("a\\b"))
    }

    @Test fun executableFormatsAreRejected() {
        assertTrue(PackRules.validateManifest(manifest(format = "so")) is PackValidation.Invalid)
        assertTrue(PackRules.validateManifest(manifest(format = "onnx")) is PackValidation.Invalid)
        assertTrue(PackRules.validateManifest(manifest(format = "py")) is PackValidation.Invalid)
    }

    @Test fun badHashAndSizeAreRejected() {
        assertTrue(PackRules.validateManifest(manifest(sha = "xyz")) is PackValidation.Invalid)
        assertTrue(PackRules.validateManifest(manifest(size = 0)) is PackValidation.Invalid)
        assertTrue(PackRules.validateManifest(manifest(size = 200L * 1024 * 1024)) is PackValidation.Invalid)
        assertTrue(PackRules.validateManifest(manifest(lang = "not a lang")) is PackValidation.Invalid)
        assertTrue(PackRules.validateManifest("not json") is PackValidation.Invalid)
    }

    private fun zipOf(entries: List<Triple<String, ByteArray, Boolean>>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            for ((name, data, stored) in entries) {
                val e = ZipEntry(name)
                if (stored) {
                    e.method = ZipEntry.STORED
                    e.size = data.size.toLong()
                    e.compressedSize = data.size.toLong()
                    e.crc = CRC32().apply { update(data) }.value
                }
                zos.putNextEntry(e)
                zos.write(data)
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    @Test fun validPackIsExtractedAndVerified() {
        val model = byteArrayOf(1, 2, 3, 4, 5, 6, 7)
        val sha = PackRules.hex(java.security.MessageDigest.getInstance("SHA-256").digest(model))
        val mj = manifest(sha = sha, size = model.size.toLong(), modelFile = "fr.tzf")
        val zip = zipOf(listOf(
            Triple("manifest.json", mj.toByteArray(), false),
            Triple("fr.tzf", model, true)
        ))
        val ex = PackExtractor.extract(zip.inputStream())
        assertNull(ex.error)
        assertNotNull(ex.manifest)
        assertEquals(sha, ex.manifest!!.sha256)
    }

    @Test fun tamperedModelIsRejected() {
        val model = byteArrayOf(1, 2, 3, 4)
        val mj = manifest(sha = "b".repeat(64), size = model.size.toLong())
        val zip = zipOf(listOf(
            Triple("manifest.json", mj.toByteArray(), false),
            Triple("fr.tzf", model, true)
        ))
        val ex = PackExtractor.extract(zip.inputStream())
        assertNotNull(ex.error)
        assertNull(ex.manifest)
    }

    @Test fun compressedModelEntryIsRejected() {
        val model = ByteArray(1024) { 7 }
        val sha = PackRules.hex(java.security.MessageDigest.getInstance("SHA-256").digest(model))
        val mj = manifest(sha = sha, size = model.size.toLong())
        val zip = zipOf(listOf(
            Triple("manifest.json", mj.toByteArray(), false),
            Triple("fr.tzf", model, false) // DEFLATED
        ))
        val ex = PackExtractor.extract(zip.inputStream())
        assertNotNull(ex.error)
    }

    @Test fun entryCountLimitIsEnforced() {
        val entries = ArrayList<Triple<String, ByteArray, Boolean>>()
        entries.add(Triple("manifest.json", manifest().toByteArray(), false))
        for (i in 0 until 10) entries.add(Triple("f$i.tzf", byteArrayOf(1), true))
        val ex = PackExtractor.extract(zipOf(entries).inputStream())
        assertNotNull(ex.error)
    }
}
