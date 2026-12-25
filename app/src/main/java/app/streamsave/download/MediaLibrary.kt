package app.streamsave.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import app.streamsave.parser.MediaKind
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.ByteBuffer

data class VideoMetadata(val duration: Long, val width: Int, val height: Int)

data class DetailedMediaMetadata(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val videoMime: String,
    val colorTransfer: Int = -1,
    val colorStandard: Int = -1,
    val colorRange: Int = -1,
    val hasAudio: Boolean = false,
    val audioMime: String = "",
)

class MediaLibrary(
    private val context: Context,
    private val customTreeUriProvider: () -> String = { "" },
) {
    private val resolver get() = context.contentResolver

    fun inspect(file: File): VideoMetadata {
        verifyFtyp(file, "响应不是标准 MP4，已阻止保存无效文件")
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val track = extractor.getTrackFormat(i)
                if (track.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    return VideoMetadata(
                        if (track.containsKey(MediaFormat.KEY_DURATION)) track.getLong(MediaFormat.KEY_DURATION) / 1000 else 0,
                        track.getInteger(MediaFormat.KEY_WIDTH),
                        track.getInteger(MediaFormat.KEY_HEIGHT),
                    )
                }
            }
            throw IOException("下载文件没有可播放的视频轨道")
        } catch (e: IllegalArgumentException) {
            throw IOException("MP4 文件损坏或格式不支持", e)
        } finally {
            extractor.release()
        }
    }

    fun inspectDetailed(file: File): DetailedMediaMetadata {
        verifyFtyp(file, "响应不是标准 MP4，已阻止保存无效文件")
        return extractDetailedMetadata { extractor ->
            extractor.setDataSource(file.absolutePath)
        }
    }

    fun inspectDetailed(uri: Uri): DetailedMediaMetadata {
        verifyFtyp(uri, "响应不是标准 MP4，已阻止保存无效文件")
        return extractDetailedMetadata { extractor ->
            extractor.setDataSource(context, uri, null)
        }
    }

    private fun extractDetailedMetadata(configure: (MediaExtractor) -> Unit): DetailedMediaMetadata {
        val extractor = MediaExtractor()
        try {
            configure(extractor)
            var videoMime = ""
            var width = 0
            var height = 0
            var videoDurationMs = 0L
            var colorTransfer = -1
            var colorStandard = -1
            var colorRange = -1
            var hasAudio = false
            var audioMime = ""
            var audioDurationMs = 0L

            for (i in 0 until extractor.trackCount) {
                val track = extractor.getTrackFormat(i)
                val mime = track.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoMime.isEmpty()) {
                    videoMime = mime
                    width = track.optInt(MediaFormat.KEY_WIDTH, 0)
                    height = track.optInt(MediaFormat.KEY_HEIGHT, 0)
                    videoDurationMs = if (track.containsKey(MediaFormat.KEY_DURATION)) {
                        track.getLong(MediaFormat.KEY_DURATION) / 1000L
                    } else {
                        0L
                    }
                    colorTransfer = track.optInt(MediaFormat.KEY_COLOR_TRANSFER, -1)
                    colorStandard = track.optInt(MediaFormat.KEY_COLOR_STANDARD, -1)
                    colorRange = track.optInt(MediaFormat.KEY_COLOR_RANGE, -1)
                } else if (mime.startsWith("audio/") && !hasAudio) {
                    hasAudio = true
                    audioMime = mime
                    audioDurationMs = if (track.containsKey(MediaFormat.KEY_DURATION)) {
                        track.getLong(MediaFormat.KEY_DURATION) / 1000L
                    } else {
                        0L
                    }
                }
            }

            if (videoMime.isEmpty()) {
                throw IOException("下载文件没有可播放的视频轨道")
            }

            return DetailedMediaMetadata(
                durationMs = if (videoDurationMs > 0L) videoDurationMs else audioDurationMs,
                width = width,
                height = height,
                videoMime = videoMime,
                colorTransfer = colorTransfer,
                colorStandard = colorStandard,
                colorRange = colorRange,
                hasAudio = hasAudio,
                audioMime = audioMime,
            )
        } catch (e: IllegalArgumentException) {
            throw IOException("MP4 文件损坏或格式不支持", e)
        } finally {
            extractor.release()
        }
    }

    private fun MediaFormat.optInt(key: String, default: Int = -1): Int =
        if (containsKey(key)) getInteger(key) else default

    fun inspectAudio(file: File): VideoMetadata {
        verifyFtyp(file, "响应不是标准 M4A/MP4 音频，已阻止保存无效文件")
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val track = extractor.getTrackFormat(i)
                if (track.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    val dur = if (track.containsKey(MediaFormat.KEY_DURATION)) track.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
                    return VideoMetadata(dur, 0, 0)
                }
            }
            throw IOException("该视频不包含可提取的音频轨道")
        } catch (e: IllegalArgumentException) {
            throw IOException("音频文件损坏或格式不支持", e)
        } finally {
            extractor.release()
        }
    }

    /**
     * Lossless native AAC/audio track extraction from an MP4 file into a standalone `.m4a` file.
     * Zero re-encoding, zero quality loss, zero external FFmpeg dependency.
     */
    suspend fun extractAudioTrack(inputMp4: File, outputM4a: File): VideoMetadata {
        verifyFtyp(inputMp4, "响应不是标准 MP4，无法提取音频")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(inputMp4.absolutePath)
            var audioIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioIndex < 0 || audioFormat == null) {
                throw IOException("该视频不包含可提取的音频轨道")
            }
            extractor.selectTrack(audioIndex)
            outputM4a.parentFile?.mkdirs()
            if (outputM4a.exists()) outputM4a.delete()

            val m = MediaMuxer(outputM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = m
            val muxTrack = m.addTrack(audioFormat)
            m.start()

            val maxInput = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)
            } else {
                512 * 1024
            }
            val buffer = ByteBuffer.allocate(maxInput)
            val info = MediaCodec.BufferInfo()
            while (true) {
                currentCoroutineContext().ensureActive()
                info.offset = 0
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime
                @Suppress("WrongConstant")
                info.flags = extractor.sampleFlags
                m.writeSampleData(muxTrack, buffer, info)
                extractor.advance()
            }
            m.stop()
            m.release()
            muxer = null
            val dur = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) audioFormat.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
            return VideoMetadata(dur, 0, 0)
        } catch (e: IOException) {
            outputM4a.delete()
            throw e
        } catch (e: Exception) {
            outputM4a.delete()
            throw IOException("无损提取音频失败：${e.message ?: e.javaClass.simpleName}", e)
        } finally {
            try { muxer?.release() } catch (_: Exception) {}
            extractor.release()
        }
    }

    private fun verifyFtyp(file: File, errorMsg: String) {
        file.inputStream().use { verifyFtypStream(it, errorMsg) }
    }

    private fun verifyFtyp(uri: Uri, errorMsg: String) {
        val stream = resolver.openInputStream(uri) ?: throw IOException(errorMsg)
        stream.use { verifyFtypStream(it, errorMsg) }
    }

    private fun verifyFtypStream(input: java.io.InputStream, errorMsg: String) {
        val bytes = ByteArray(12)
        var read = 0
        while (read < bytes.size) {
            val n = input.read(bytes, read, bytes.size - read)
            if (n < 0) break
            read += n
        }
        if (read != 12 || String(bytes, 4, 4, Charsets.US_ASCII) != "ftyp") {
            throw IOException(errorMsg)
        }
    }

    fun create(
        title: String,
        id: Long,
        metadata: VideoMetadata,
        kind: MediaKind = MediaKind.VIDEO,
        qualityTag: String = "",
    ): Uri {
        val safe = title.replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_").take(40).trim().ifBlank { "视频号" }
        val suffixTag = qualityTag.replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|\\s]"), "").take(10)
        val ext = if (kind == MediaKind.AUDIO) "m4a" else "mp4"
        val mime = if (kind == MediaKind.AUDIO) "audio/mp4" else "video/mp4"
        val fileName = if (suffixTag.isNotBlank()) "${safe}_${suffixTag}_${id}.$ext" else "${safe}_${id}.$ext"
        val customTree = customTreeUriProvider().trim()
        if (customTree.isNotBlank()) {
            return createInCustomTree(customTree, fileName, mime)
        }
        return createInDownloads(fileName, mime, metadata)
    }

    fun saveCoverImage(title: String, bytes: ByteArray, mimeType: String): Uri {
        val safe = title.replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_").take(38).trim().ifBlank { "视频号封面" }
        val ext = if (mimeType.contains("png", ignoreCase = true)) "png" else "jpg"
        val mime = if (ext == "png") "image/png" else "image/jpeg"
        val fileName = "${safe}_封面_${System.currentTimeMillis() % 100000}.$ext"
        val customTree = customTreeUriProvider().trim()
        val uri = if (customTree.isNotBlank()) {
            createInCustomTree(customTree, fileName, mime)
        } else {
            createInDownloads(fileName, mime, VideoMetadata(0, 0, 0))
        }
        try {
            resolver.openOutputStream(uri, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: throw IOException("无法写入封面图片")
            publish(uri, bytes.size.toLong())
            return uri
        } catch (e: Exception) {
            delete(uri.toString())
            throw e
        }
    }

    private fun createInDownloads(fileName: String, mime: String, metadata: VideoMetadata): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.MediaColumns.DATE_ADDED, System.currentTimeMillis() / 1000)
            if (metadata.duration > 0) put(MediaStore.MediaColumns.DURATION, metadata.duration)
            if (metadata.width > 0) put(MediaStore.MediaColumns.WIDTH, metadata.width)
            if (metadata.height > 0) put(MediaStore.MediaColumns.HEIGHT, metadata.height)
        }
        return resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("无法在 Download 目录创建文件，请检查存储空间")
    }

    private fun createInCustomTree(rawTreeUri: String, fileName: String, mime: String): Uri {
        val treeUri = try {
            Uri.parse(rawTreeUri)
        } catch (_: Exception) {
            throw IOException("自定义下载目录无效，请在设置中重新选择")
        }
        val parentDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: IllegalArgumentException) {
            throw IOException("自定义下载目录无效，请在设置中重新选择")
        }
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        return try {
            DocumentsContract.createDocument(resolver, parentDocUri, mime, fileName)
                ?: throw IOException("无法在自定义目录创建文件，请检查目录是否仍存在")
        } catch (e: SecurityException) {
            throw IOException("自定义下载目录访问权限已失效，请在「设置 → 保存位置」重新选择", e)
        } catch (e: FileNotFoundException) {
            throw IOException("自定义下载目录不存在，请在「设置 → 保存位置」重新选择", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("自定义下载目录不可写，请在「设置 → 保存位置」重新选择", e)
        }
    }

    suspend fun copy(file: File, uri: Uri) {
        resolver.openOutputStream(uri, "w")?.use { out ->
            file.inputStream().use { input ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.flush()
            }
        } ?: throw IOException("无法写入目标下载目录")
    }

    fun publish(uri: Uri, length: Long) {
        if (isSafDocument(uri)) return
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
            put(MediaStore.MediaColumns.SIZE, length)
        }
        if (resolver.update(uri, values, null, null) != 1) throw IOException("文件保存入库失败")
    }

    fun isPublished(raw: String): Boolean {
        if (raw.isBlank()) return false
        val uri = Uri.parse(raw)
        if (isSafDocument(uri)) return false
        return try {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.IS_PENDING), null, null, null)?.use {
                it.moveToFirst() && it.getInt(0) == 0
            } ?: false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun exists(raw: String): Boolean {
        if (raw.isBlank()) return false
        val uri = Uri.parse(raw)
        if (!isSafDocument(uri) && !isPublished(raw)) return false
        return try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: FileNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun delete(raw: String) {
        if (raw.isBlank()) return
        val uri = Uri.parse(raw)
        if (isSafDocument(uri)) {
            try {
                DocumentsContract.deleteDocument(resolver, uri)
            } catch (_: FileNotFoundException) {
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
            return
        }
        val present = try {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.moveToFirst() } ?: false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
        if (present) resolver.delete(uri, null, null)
    }

    private fun isSafDocument(uri: Uri): Boolean =
        DocumentsContract.isDocumentUri(context, uri) || uri.authority?.contains("documents") == true
}
