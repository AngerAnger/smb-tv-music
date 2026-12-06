package com.smbmusic.tv.smb

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import jcifs.CIFSContext
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile

/**
 * 让 ExoPlayer 直接读取 smb:// 文件（随机访问，支持 seek）。
 */
@OptIn(UnstableApi::class)
class SmbDataSource(private val context: CIFSContext) : BaseDataSource(true) {

    private var file: SmbRandomAccessFile? = null
    private var currentUri: Uri? = null
    private var bytesRemaining: Long = 0

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val smbFile = SmbFile(dataSpec.uri.toString(), context)
        val totalLength = smbFile.length()
        val access = SmbRandomAccessFile(smbFile, "r")
        access.seek(dataSpec.position)
        file = access
        currentUri = dataSpec.uri
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            totalLength - dataSpec.position
        }
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val toRead = minOf(length.toLong(), bytesRemaining).toInt()
        val read = file?.read(buffer, offset, toRead) ?: -1
        if (read == -1) return C.RESULT_END_OF_INPUT
        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        try {
            file?.close()
        } finally {
            file = null
            currentUri = null
            transferEnded()
        }
    }
}

@OptIn(UnstableApi::class)
class SmbDataSourceFactory(private val context: CIFSContext) : DataSource.Factory {
    override fun createDataSource(): DataSource = SmbDataSource(context)
}
