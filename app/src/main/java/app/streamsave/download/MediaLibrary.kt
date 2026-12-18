package app.streamsave.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

data class VideoMetadata(val duration: Long, val width: Int, val height: Int)

class MediaLibrary(
    private val context: Context,
    private val customTreeUriProvider: () -> String = { "" },
) {
    private val resolver get() = context.contentResolver

    fun inspect(file: File): VideoMetadata {
        file.inputStream().use {
            val bytes = ByteArray(12)
            if (it.read(bytes) != 12 || String(bytes, 4, 4, Charsets.US_ASCII) != "ftyp") {
                throw IOException("响应不是标准 MP4，已阻止保存无效文件")
            }
        }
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

    fun create(title: String, id: Long, metadata: VideoMetadata): Uri {
        val safe = title.replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_").take(45).trim().ifBlank { "视频号" }
        val fileName = "${safe}_${id}.mp4"
        val customTree = customTreeUriProvider().trim()
        if (customTree.isNotBlank()) {
            return createInCustomTree(customTree, fileName)
        }
        return createInDownloads(fileName, metadata)
    }

    private fun createInDownloads(fileName: String, metadata: VideoMetadata): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.MediaColumns.DATE_ADDED, System.currentTimeMillis() / 1000)
            if (metadata.duration > 0) put(MediaStore.MediaColumns.DURATION, metadata.duration)
            if (metadata.width > 0) put(MediaStore.MediaColumns.WIDTH, metadata.width)
            if (metadata.height > 0) put(MediaStore.MediaColumns.HEIGHT, metadata.height)
        }
        return resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("无法在 Download 目录创建视频，请检查存储空间")
    }

    private fun createInCustomTree(rawTreeUri: String, fileName: String): Uri {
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
            DocumentsContract.createDocument(resolver, parentDocUri, "video/mp4", fileName)
                ?: throw IOException("无法在自定义目录创建视频，请检查目录是否仍存在")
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
        // SAF custom-folder documents do not have MediaStore IS_PENDING; bytes are already committed on close.
        if (isSafDocument(uri)) return
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
            put(MediaStore.MediaColumns.SIZE, length)
        }
        if (resolver.update(uri, values, null, null) != 1) throw IOException("视频保存入库失败")
    }

    fun isPublished(raw: String): Boolean {
        if (raw.isBlank()) return false
        val uri = Uri.parse(raw)
        // For SAF URIs, never assume crash-interrupted writes are complete; re-copy from verified .part file.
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
                // Already deleted by user.
            } catch (_: SecurityException) {
                // Permission revoked or already deleted.
            } catch (_: IllegalArgumentException) {
                // Invalid or already removed.
            }
            return
        }
        // Android 16+ may throw SecurityException when deleting an already removed MediaStore row.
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
