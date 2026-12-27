package com.local.ktv

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class HomeUpdaterTest {
    private val name = "maidong-ktv-home.apk"
    private val url = "https://github.com/himushroom/maidong-ktv/releases/download/v1.6.4/$name"
    private val json = """{"tag_name":"v1.6.4","prerelease":false,"draft":false,"body":"升级",
        "assets":[{"name":"maidong-mic.apk"},{"name":"$name","size":24035407,"browser_download_url":"$url"}]}"""

    @Test fun selectsOnlyHomeTvAsset() {
        val release = HomeUpdater.parse(json, "1.6.3")!!
        assertEquals(url, release.url)
        assertEquals("升级", release.notes)
        assertEquals("1.6.4", release.version)
        assertEquals(24035407L, release.size)
        assertEquals("1.6.4", HomeUpdater.parse(json.replace(name, "maidong-ktv-home-1.6.4.apk"), "1.6.3")!!.version)
    }

    @Test fun skipsUnreleasedEqualAndOlderVersions() {
        for (current in listOf("1.6.4", "1.6.10", "1.7.0")) assertNull(HomeUpdater.parse(json, current))
        for (flag in listOf("draft", "prerelease")) {
            assertNull(HomeUpdater.parse(json.replace("\"$flag\":false","\"$flag\":true"), "1.6.3"))
        }
        assertNull(HomeUpdater.parse(json.replace("v1.6.4","v2.0.0-beta"), "1.6.3"))
    }

    @Test fun rejectsUnexpectedSourceOrFile() {
        for (bad in listOf(json.replace("himushroom","other"),json.replace("https:", "http:"),
            json.replace(name,"other.apk"),json.replace("24035407","900000000"))) {
            assertThrows(RuntimeException::class.java) {
                HomeUpdater.parse(bad, "1.6.3")
            }
        }
    }

    @Test fun verifiesLengthAndDigestBeforeInstall() {
        val file = File.createTempFile("home-updater", ".apk")
        val release = HomeUpdater.Release("1.6.4", url, 3L,
            "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", "")
        try {
            HomeUpdater.save("abc".byteInputStream(), file, release)
            assertEquals("abc", file.readText())
            for (bad in listOf("ab","abcd","abd")) {
                assertThrows(IllegalArgumentException::class.java) {
                    HomeUpdater.save(bad.byteInputStream(), file, release)
                }
            }
        } finally { file.delete() }
    }
}
