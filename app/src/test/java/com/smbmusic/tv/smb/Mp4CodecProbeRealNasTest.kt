package com.smbmusic.tv.smb

import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test

/**
 * 抽样解析 NAS 上 mp4 的编码格式，确认 Android TV 硬解兼容性。
 * 凭据通过环境变量注入，未设置则跳过。
 */
class Mp4CodecProbeRealNasTest {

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
    fun probe_uniformSample_reportCodecDistribution() {
        val ctx = SmbRepository.newContext(config)
        val songs = SmbRepository.scan(config)
        assertTrue(songs.size >= 10)

        val step = songs.size / 10
        val samples = (0..9).map { songs[it * step] }

        val dist = HashMap<String, Int>()
        var failures = 0
        samples.forEachIndexed { i, song ->
            val c = Mp4CodecProbe.probe(song.songUrl, ctx)
            println("SAMPLE[$i] ${song.title}: video=${c.video ?: "?"} audio=${c.audio ?: "?"}")
            if (c.video == null && c.audio == null) failures++
            if (c.audio == null && c.video != null) {
                // 找出 moov 里实际的音频 fourcc，诊断未识别编码
                val raw = Mp4CodecProbe.rawFourccs(song.songUrl, ctx)
                println("  UNRECOGNIZED fourccs: $raw")
            }
            dist["${c.video}/${c.audio}"] = (dist["${c.video}/${c.audio}"] ?: 0) + 1
        }
        println("DIST=$dist FAILURES=$failures")

        assertTrue("超过半数样本解析失败", failures <= samples.size / 2)
    }
}
