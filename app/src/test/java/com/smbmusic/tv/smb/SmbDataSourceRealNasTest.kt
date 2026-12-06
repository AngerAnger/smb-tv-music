package com.smbmusic.tv.smb

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.mock

/**
 * 用真实 NAS 验证 SmbDataSource（ExoPlayer 播放时真正调用的层）：
 * open/read/close/position 语义与 jcifs 直读逐字节比对。
 * 凭据通过环境变量注入，未设置则跳过。
 */
class SmbDataSourceRealNasTest {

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

    private fun uriFor(url: String): Uri = mock(Uri::class.java).apply {
        doReturn(url).`when`(this).toString()
    }

    private fun noopListener() = object : TransferListener {
        override fun onTransferInitializing(source: androidx.media3.datasource.DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
        override fun onTransferStart(source: androidx.media3.datasource.DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
        override fun onBytesTransferred(source: androidx.media3.datasource.DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {}
        override fun onTransferEnd(source: androidx.media3.datasource.DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    }

    @Test
    fun open_fromStart_lengthMatchesAndBytesMatchDirectRead() {
        val ctx = SmbRepository.newContext(config)
        val song = SmbRepository.scan(config).first()
        val smbFile = SmbFile(song.songUrl, ctx)
        val expectedSize = smbFile.length()
        println("FILE=${song.songUrl} SIZE=$expectedSize")

        val ds = SmbDataSource(ctx)
        ds.addTransferListener(noopListener())
        val opened = ds.open(DataSpec(uriFor(song.songUrl), 0, C.LENGTH_UNSET.toLong()))
        assertEquals("open() 应返回整个文件大小", expectedSize, opened)

        val buf = ByteArray(1024)
        assertEquals(1024, ds.read(buf, 0, 1024))
        ds.close()

        val raf = SmbRandomAccessFile(smbFile, "r")
        val ref = ByteArray(1024)
        raf.read(ref, 0, 1024)
        raf.close()
        assertArrayEquals("开头 1KB 应与直读完全一致", ref, buf)
    }

    @Test
    fun open_atPosition_seekSemanticsMatchDirectRead() {
        val ctx = SmbRepository.newContext(config)
        val song = SmbRepository.scan(config).first()
        val smbFile = SmbFile(song.songUrl, ctx)
        val pos = 1_000_000L

        val ds = SmbDataSource(ctx)
        ds.addTransferListener(noopListener())
        val opened = ds.open(DataSpec(uriFor(song.songUrl), pos, C.LENGTH_UNSET.toLong()))
        assertEquals("从中间打开应返回剩余字节", smbFile.length() - pos, opened)

        val buf = ByteArray(512)
        assertEquals(512, ds.read(buf, 0, 512))
        ds.close()

        val raf = SmbRandomAccessFile(smbFile, "r")
        raf.seek(pos)
        val ref = ByteArray(512)
        raf.read(ref, 0, 512)
        raf.close()
        assertArrayEquals("position=1MB 处 512B 应与 seek 后直读一致", ref, buf)
    }

    @Test
    fun open_withLength_stopsAtRangeEnd() {
        val ctx = SmbRepository.newContext(config)
        val song = SmbRepository.scan(config).first()

        val ds = SmbDataSource(ctx)
        ds.addTransferListener(noopListener())
        val opened = ds.open(DataSpec(uriFor(song.songUrl), 0, 4096L))
        assertEquals(4096L, opened)

        var total = 0
        val buf = ByteArray(2048)
        while (true) {
            val n = ds.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            total += n
        }
        ds.close()
        assertEquals("限定 4KB 范围读尽后应返回 END_OF_INPUT", 4096, total)
    }

    @Test
    fun reuse_sameInstanceCanBeReopened() {
        val ctx = SmbRepository.newContext(config)
        val song = SmbRepository.scan(config).first()

        val ds = SmbDataSource(ctx)
        ds.addTransferListener(noopListener())
        repeat(2) { round ->
            val opened = ds.open(DataSpec(uriFor(song.songUrl), round * 100L, 256L))
            assertEquals(256L, opened)
            val buf = ByteArray(16)
            assertEquals(16, ds.read(buf, 0, 16))
            ds.close()
        }
        assertTrue(true)
    }
}
