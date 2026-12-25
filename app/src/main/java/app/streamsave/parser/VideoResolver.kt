package app.streamsave.parser

enum class MediaKind { VIDEO, AUDIO }

data class VideoOption(
    val id: String,
    val label: String,
    val detail: String = "",
    val url: String,
    val sizeBytes: Long = -1L,
    val kind: MediaKind = MediaKind.VIDEO,
    val requiresAudioExtract: Boolean = false,
    val prefixId: String = "",
)

data class VideoInfo(
    val sourceUrl: String,
    val title: String,
    val author: String = "",
    val coverUrl: String = "",
    val videoUrl: String = "",
    val notice: String = "",
    val needsLogin: Boolean = false,
    val prefixId: String = "",
    /** Verified downloadable video quality options sorted highest-first (index 0 = best / 原画). */
    val options: List<VideoOption> = emptyList(),
    /** Direct audio stream if available, or lossless M4A extraction option from smallest video stream. */
    val audioOption: VideoOption? = null,
    /** Selected quality tag persisted on download history entries (e.g. "原画", "高清", "纯音频"). */
    val qualityLabel: String = "",
    val mediaKind: MediaKind = MediaKind.VIDEO,
    val extractAudio: Boolean = false,
) {
    val downloadable: Boolean get() = videoUrl.isNotBlank() || options.any { it.url.isNotBlank() }

    /** Returns the list of selectable video options (always >= 1 when downloadable). */
    val effectiveVideoOptions: List<VideoOption>
        get() = when {
            options.isNotEmpty() -> options
            videoUrl.isNotBlank() -> listOf(
                VideoOption(
                    id = "default",
                    label = qualityLabel.ifBlank { "原画" },
                    detail = "默认画质",
                    url = videoUrl,
                    prefixId = prefixId,
                ),
            )
            else -> emptyList()
        }

    /** Returns the audio download option (either direct Tencent audio stream or lossless M4A extraction). */
    val effectiveAudioOption: VideoOption?
        get() = audioOption ?: effectiveVideoOptions.lastOrNull()?.let { smallest ->
            VideoOption(
                id = "extract_audio",
                label = "纯音频",
                detail = "原音质 M4A 提取",
                url = smallest.url,
                sizeBytes = -1L,
                kind = MediaKind.AUDIO,
                requiresAudioExtract = true,
                prefixId = smallest.prefixId,
            )
        }

    /** Builds a concrete download target VideoInfo for the user's chosen quality or audio option. */
    fun selectOption(option: VideoOption): VideoInfo = copy(
        videoUrl = option.url,
        prefixId = option.prefixId,
        qualityLabel = option.label,
        mediaKind = option.kind,
        extractAudio = option.requiresAudioExtract,
    )
}

interface VideoResolver { suspend fun resolve(source: String): VideoInfo }

class ResolveException(message: String) : java.io.IOException(message)
