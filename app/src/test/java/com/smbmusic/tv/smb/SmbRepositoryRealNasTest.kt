package com.smbmusic.tv.smb

import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test

/**
 * 针对真实 NAS 的集成测试：需要 NAS 在局域网内可达。
 * 凭据通过环境变量注入（NAS_HOST / NAS_SHARE / NAS_USER / NAS_PASSWORD），未设置则跳过。
 */
class SmbRepositoryRealNasTest {

    private val config by lazy {
        SmbConfig(
            host = System.getenv("NAS_HOST").orEmpty(),
            share = System.getenv("NAS_SHARE").orEmpty(),
            user = System.getenv("NAS_USER").orEmpty(),
            password = System.getenv("NAS_PASSWORD").orEmpty(),
        )
    }

    @Before
    fun requireNasEnv() {
        Assume.assumeTrue(
            "未设置 NAS_HOST 等环境变量，跳过真实 NAS 测试",
            !System.getenv("NAS_HOST").isNullOrBlank(),
        )
    }

    @Test
    fun realNas_scan_songsAndCovers() {
        val songs = SmbRepository.scan(config)

        println("TOTAL=${songs.size}")
        val withCover = songs.count { it.coverUrl != null }
        println("WITH_COVER=$withCover")
        songs.take(20).forEach {
            println("  title=${it.title} | cover=${it.coverUrl ?: "-"}")
        }

        assertTrue("扫描结果为空，请确认 A3/songs 下有 .mp4", songs.isNotEmpty())

        val missing = songs.filter { it.coverUrl == null }
        println("MISSING_COVER=${missing.size}")
        missing.take(10).forEach { println("  no-cover: ${it.title}") }
    }

    @Test
    fun realNas_browse_hidesDataDirsAndDetectsSongs() {
        val ctx = SmbRepository.newContext(config)
        val root = "smb://${config.host}/${config.share}/"
        val listing = SmbRepository.browse(root, ctx)

        println("FOLDERS=${listing.folders}")
        println("HAS_SONGS=${listing.hasSongs}")

        assertTrue("根目录应识别到 songs/", listing.hasSongs)
        assertTrue(
            "songs/covers 不应出现在可进入列表中",
            listing.folders.none { it.lowercase() == "songs" || it.lowercase() == "covers" },
        )
        assertTrue("@eaDir 等隐藏目录应被过滤", listing.folders.none { it.startsWith("@") })
        assertTrue(SmbRepository.isShareRoot(root, config))
        assertTrue(!SmbRepository.isShareRoot("${root}abc/", config))
    }

    @Test
    fun realNas_readFirstBytesOfOneSong() {
        val songs = SmbRepository.scan(config)
        val first = songs.first()
        val f = jcifs.smb.SmbFile(first.songUrl, SmbRepository.newContext(config))
        println("FILE=${first.songUrl}")
        println("SIZE=${f.length()}")
        f.openInputStream().use { ins ->
            val buf = ByteArray(1024)
            val n = ins.read(buf)
            println("READ_BYTES=$n head=${buf.take(12).joinToString(" ") { "%02X".format(it) }}")
        }
        assertTrue(f.length() > 0)
    }
}
