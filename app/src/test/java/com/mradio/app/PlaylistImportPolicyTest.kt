package com.mradio.app

import java.net.URI
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PlaylistImportPolicyTest {
    private fun host(url: String): String? = runCatching {
        URI(url).let { it.host?.takeIf { _ -> it.userInfo == null } }
    }.getOrNull()
    private fun plan(content: String, urls: Set<String> = emptySet(), current: Int = urls.size) =
        PlaylistImportPolicy.plan(content, urls, current, ::host)

    @Test fun sharedValidationRejectsAnInvalidLaterEntryBeforePersistence() {
        var writes = 0
        var shown = 0
        assertThrows(IllegalArgumentException::class.java) {
            val entries = plan("#EXTINF:-1,Valid\nhttps://radio.example.test/a\nhttp://x")
            PlaylistImportPolicy.commitBatch(entries.size, persist = { writes++; true },
                rollback = {}, publish = { shown++ })
        }
        assertEquals(0, writes)
        assertEquals(0, shown)
        assertThrows(IllegalArgumentException::class.java) {
            plan("https://name:secret@example.test/radio")
        }
        assertThrows(IllegalArgumentException::class.java) { plan("file:///some/path") }
        assertThrows(IllegalArgumentException::class.java) {
            plan("https://example.test/" + "x".repeat(2048))
        }
    }

    @Test fun orderNamesDuplicatesAndLimitsMatchLibraryRules() {
        val entries = plan("\uFEFF#EXTM3U\n#EXTINF:-1,First\nhttps://radio.example.test/a\n" +
            "#EXTINF:-1,Duplicate\nhttps://radio.example.test/a\nhttps://other.example.test/b\n" +
            "https://known.example.test/c", setOf("https://known.example.test/c"))
        assertEquals(listOf("First", "other.example.test"), entries.map { it.name })
        assertEquals(listOf("https://radio.example.test/a", "https://other.example.test/b"), entries.map { it.url })
        val many = (0 until 500).joinToString("\n") { "https://example.test/$it" }
        assertEquals(500, plan(many).size)
        assertThrows(IllegalArgumentException::class.java) { plan(many + "\nhttps://example.test/new") }
        assertThrows(IllegalArgumentException::class.java) { plan("https://example.test/a", current = 500) }
        assertThrows(IllegalArgumentException::class.java) { plan("#".repeat(200_001)) }
    }

    @Test fun oneCommitOnePublishRollbackOnFailureAndNoWriteForEmpty() {
        val calls = mutableListOf<String>()
        assertEquals(500, PlaylistImportPolicy.commitBatch(500, { calls += "commit"; true },
            { calls += "rollback" }, { calls += "publish" }))
        assertEquals(listOf("commit", "publish"), calls)
        calls.clear()
        assertThrows(IllegalStateException::class.java) {
            PlaylistImportPolicy.commitBatch(3, { calls += "commit"; false }, { calls += "rollback" }, { calls += "publish" })
        }
        assertEquals(listOf("commit", "rollback"), calls)
        calls.clear()
        assertThrows(IllegalStateException::class.java) {
            PlaylistImportPolicy.commitBatch(3, { calls += "commit"; error("write") }, { calls += "rollback" }, { calls += "publish" })
        }
        assertEquals(listOf("commit", "rollback"), calls)
        assertEquals(0, PlaylistImportPolicy.commitBatch(0, { error("unused") }, { error("unused") }, { error("unused") }))
    }

    @Test fun appUsesSharedUrlValidationAndSingleSnapshotTransactionOffMain() {
        fun source(path: String) = listOf(File(path), File("../" + path)).first { it.isFile }.readText()
        val lib = source("app/src/main/java/com/mradio/app/Library.kt")
        val import = lib.substringAfter("fun importCustomPlaylist(content: String)").substringBefore("fun addToMine(")
        assertTrue(import.contains("PlaylistImportPolicy.plan("))
        assertTrue(import.contains("PlaylistImportPolicy.commitBatch("))
        assertFalse(import.contains("saveCustomStation("))
        assertTrue(import.contains("putString(\"added\", stationJson).putString(\"mine\", mineJson).commit()"))
        assertTrue(lib.substringAfter("fun saveCustomStation(").substringBefore("fun deleteCustomStation(")
            .contains("PlaylistImportPolicy.validatedHost"))
        val ui = source("app/src/main/java/com/mradio/app/RadioSettings.kt")
            .substringAfter("val playlistImportLauncher").substringBefore("var editingStation")
        assertTrue(ui.contains("withContext(Dispatchers.IO)"))
        assertTrue(ui.contains("Library.importCustomPlaylist(data)"))
    }
}
