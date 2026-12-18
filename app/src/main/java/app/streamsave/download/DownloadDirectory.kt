package app.streamsave.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

object DownloadDirectory {
    const val DEFAULT_LABEL = "Download（默认下载目录）"
    const val DEFAULT_SHORT_LABEL = "Download"

    /** Initial SAF picker hint pointing directly to the system Download folder. */
    fun defaultPickerInitialUri(): Uri =
        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")

    fun takePersistablePermission(context: Context, treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: SecurityException) {
            // Some OEM document providers only grant temporary or partial flags; verify on write.
        }
    }

    fun releasePersistablePermission(context: Context, rawTreeUri: String) {
        if (rawTreeUri.isBlank()) return
        val uri = Uri.parse(rawTreeUri)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            // Already released or never persisted.
        } catch (_: IllegalArgumentException) {
            // Invalid URI.
        }
    }

    fun hasWritePermission(context: Context, rawTreeUri: String): Boolean {
        if (rawTreeUri.isBlank()) return false
        val target = Uri.parse(rawTreeUri)
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == target && it.isWritePermission
        }
    }

    /** Formats a SAF tree URI into a readable path (e.g. "Download/视频号" or folder display name). */
    fun formatDisplayLabel(context: Context, treeUri: Uri): String {
        val docId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: IllegalArgumentException) {
            ""
        }
        if (docId.startsWith("primary:", ignoreCase = true)) {
            val rel = docId.substringAfter(':').trim('/')
            return if (rel.isBlank()) "内部存储根目录" else rel
        }
        if (docId.contains(':')) {
            val volume = docId.substringBefore(':')
            val rel = docId.substringAfter(':').trim('/')
            if (rel.isNotBlank()) return "$volume/$rel"
        }
        // Fallback: query provider display name for non-primary/cloud SAF trees.
        try {
            if (docId.isNotBlank()) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore provider query error and fall back to URI segment.
        }
        return treeUri.lastPathSegment?.substringAfter(':')?.trim('/').takeIf { !it.isNullOrBlank() }
            ?: "自定义目录"
    }

    fun shortLabel(downloadTreeUri: String, downloadDirLabel: String): String {
        if (downloadTreeUri.isBlank()) return DEFAULT_SHORT_LABEL
        val trimmed = downloadDirLabel.trim().trimEnd('/')
        if (trimmed.isBlank()) return "自定义目录"
        val leaf = trimmed.substringAfterLast('/')
        return if (leaf.length <= 14) leaf else leaf.take(13) + "…"
    }
}
