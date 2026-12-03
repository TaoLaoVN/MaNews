package com.manews.app

import com.manews.app.update.parseUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class UpdateManifestTest {
    private val base = "https://downloads.mahung.space/"
    private val hash = "a".repeat(64)

    private fun json(
        code: Int = 6,
        url: String = "${base}MaNews-1.4.0.apk",
        sha: String = hash,
        size: Long = 100
    ) = """{"versionCode":$code,"versionName":"1.4.0","url":"$url","sha256":"$sha","size":$size,"notes":" Mới "}"""

    @Test
    fun newerVersionIsOffered() {
        val update = parseUpdate(json(sha = hash.uppercase()), 5, base)!!
        assertEquals("1.4.0", update.versionName)
        assertEquals(hash, update.sha256)
        assertEquals("Mới", update.notes)
    }

    @Test
    fun sameOrOlderVersionIsIgnored() {
        assertNull(parseUpdate(json(code = 5), 5, base))
        assertNull(parseUpdate(json(code = 4), 5, base))
    }

    @Test
    fun unsafeOrBrokenManifestIsRejected() {
        listOf(
            json(url = "https://example.com/MaNews.apk"),
            json(url = "http://downloads.mahung.space/MaNews.apk"),
            json(url = "https://downloads.mahung.space.example.com/MaNews.apk"),
            json(sha = "abc"),
            json(size = 0),
            "{}",
            "",
            "<html>Not Found</html>"
        ).forEach { bad ->
            assertThrows(bad, IllegalArgumentException::class.java) { parseUpdate(bad, 5, base) }
        }
    }
}
