package com.smbmusic.tv.smb

import jcifs.CIFSContext
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

data class Mp4Codecs(val video: String?, val audio: String?)

/**
 * 只用少量随机读解析 mp4 顶层 box，定位 moov 中的 stsd，提取视频/音频编码 fourcc。
 * 用于抽样确认电视硬解兼容性，无需下载整个文件。
 */
object Mp4CodecProbe {

    private val VIDEO = setOf("avc1", "avc3", "hvc1", "hev1", "mp4v", "av01", "vp09", "vp08")
    private val AUDIO = setOf(
        "mp4a", "ac-3", "ec-3", "opus", "Opus", "fLaC", "alac", ".mp3",
        "samr", "sawb", "sawp", "lpcm", "sowt", "twos",
    )

    fun probe(url: String, ctx: CIFSContext): Mp4Codecs {
        val f = SmbFile(url, ctx)
        val raf = SmbRandomAccessFile(f, "r")
        try {
            val size = f.length()
            var pos = 0L
            while (pos + 8 <= size) {
                raf.seek(pos)
                val head = ByteArray(8)
                readFully(raf, head)
                val bb = ByteBuffer.wrap(head)
                var sz = bb.int.toLong() and 0xFFFFFFFFL
                val type = String(head, 4, 4, StandardCharsets.US_ASCII)
                var dataStart = pos + 8
                if (sz == 1L) { // 64-bit largesize
                    val ext = ByteArray(8)
                    readFully(raf, ext)
                    sz = ByteBuffer.wrap(ext).long
                    dataStart += 8
                } else if (sz == 0L) { // 延伸到文件尾
                    sz = size - pos
                }
                if (sz < 8) break
                if (type == "moov") {
                    val len = minOf(sz - (dataStart - pos), 32_000_000L).toInt()
                    val moov = ByteArray(len)
                    readFully(raf, moov)
                    return codecsInMoov(moov)
                }
                pos += sz
            }
            return Mp4Codecs(null, null)
        } finally {
            raf.close()
        }
    }

    private fun codecsInMoov(moov: ByteArray): Mp4Codecs {
        var video: String? = null
        var audio: String? = null
        val needle = "stsd".toByteArray(StandardCharsets.US_ASCII)
        var i = 0
        while (i + 20 <= moov.size) {
            val idx = indexOf(moov, needle, i) ?: break
            // idx 指向 'stsd' 类型码；其后：version/flags(4) entry_count(4) entry_size(4) format(4)
            val fourcc = String(moov, idx + 16, 4, StandardCharsets.US_ASCII)
            if (fourcc in VIDEO && video == null) video = fourcc
            if (fourcc in AUDIO && audio == null) audio = fourcc
            i = idx + 4
        }
        return Mp4Codecs(video, audio)
    }

    /** 诊断用：返回 moov 中所有 stsd entry 的原始 fourcc。 */
    fun rawFourccs(url: String, ctx: CIFSContext): List<String> {
        val f = SmbFile(url, ctx)
        val raf = SmbRandomAccessFile(f, "r")
        try {
            val size = f.length()
            var pos = 0L
            while (pos + 8 <= size) {
                raf.seek(pos)
                val head = ByteArray(8)
                readFully(raf, head)
                val bb = ByteBuffer.wrap(head)
                var sz = bb.int.toLong() and 0xFFFFFFFFL
                val type = String(head, 4, 4, StandardCharsets.US_ASCII)
                var dataStart = pos + 8
                if (sz == 1L) {
                    val ext = ByteArray(8)
                    readFully(raf, ext)
                    sz = ByteBuffer.wrap(ext).long
                    dataStart += 8
                } else if (sz == 0L) {
                    sz = size - pos
                }
                if (sz < 8) break
                if (type == "moov") {
                    val len = minOf(sz - (dataStart - pos), 32_000_000L).toInt()
                    val moov = ByteArray(len)
                    readFully(raf, moov)
                    val needle = "stsd".toByteArray(StandardCharsets.US_ASCII)
                    val out = ArrayList<String>()
                    var i = 0
                    while (i + 20 <= moov.size) {
                        val idx = indexOf(moov, needle, i) ?: break
                        out.add(String(moov, idx + 16, 4, StandardCharsets.US_ASCII))
                        i = idx + 4
                    }
                    return out
                }
                pos += sz
            }
            return emptyList()
        } finally {
            raf.close()
        }
    }

    private fun readFully(raf: SmbRandomAccessFile, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val n = raf.read(buf, off, buf.size - off)
            if (n < 0) break
            off += n
        }
    }

    private fun indexOf(data: ByteArray, needle: ByteArray, from: Int): Int? {
        outer@ for (i in from..data.size - needle.size) {
            for (j in needle.indices) if (data[i + j] != needle[j]) continue@outer
            return i
        }
        return null
    }
}
