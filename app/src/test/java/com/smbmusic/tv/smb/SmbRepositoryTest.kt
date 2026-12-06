package com.smbmusic.tv.smb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmbRepositoryTest {

    private fun remote(name: String, isFile: Boolean = true, url: String = "smb://192.168.1.10/music/$name") =
        RemoteFile(name = name, isFile = isFile, url = url)

    @Test
    fun matchSongs_keepsMp4Only_sortsAndMatchesCoverByName() {
        val files = listOf(
            remote("Song B.mp4"),
            remote("Song A.mp4"),
            remote("No Cover.mp4"),
            remote("readme.txt"),
            remote("sub", isFile = false),
            remote("Dance Song.MP4"),
        )
        val covers = listOf(
            remote("Song A.jpg"),
            remote("Song B.PNG"),
            remote("Dance Song.png"),
        ).associate { it.name.substringBeforeLast('.').lowercase() to it }

        val result = SmbRepository.matchSongs(files, covers)

        println("RESULT:")
        result.forEach { println("  title=${it.title} song=${it.songUrl} cover=${it.coverUrl}") }

        assertEquals(
            listOf("Dance Song", "No Cover", "Song A", "Song B"),
            result.map { it.title },
        )
        assertNull(result.first { it.title == "No Cover" }.coverUrl)
        assertNotNull(result.first { it.title == "Song A" }.coverUrl)
        assertNotNull(result.first { it.title == "Song B" }.coverUrl)
        assertEquals("smb://192.168.1.10/music/Dance Song.png", result.first { it.title == "Dance Song" }.coverUrl)
        assertTrue(result.all { it.songUrl.endsWith(".mp4") || it.songUrl.endsWith(".MP4") })
    }

    @Test
    fun matchSongs_returnsEmptyWhenNoMp4() {
        val files = listOf(remote("readme.txt"), remote("music.mp3"))
        assertTrue(SmbRepository.matchSongs(files, emptyMap()).isEmpty())
    }
}
